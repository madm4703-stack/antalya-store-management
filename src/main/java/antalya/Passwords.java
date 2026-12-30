package antalya;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.*;
import java.util.*;

/** Per-user salted PBKDF2; no plaintext passwords in SQLite. */
public final class Passwords {
    private static final int ITERATIONS = 120_000;
    private Passwords() {}
    public static String hash(char[] password) {
        byte[] salt = new byte[16]; new SecureRandom().nextBytes(salt);
        return ITERATIONS + ":" + Base64.getEncoder().encodeToString(salt) + ":" +
               Base64.getEncoder().encodeToString(derive(password, salt, ITERATIONS));
    }
    public static boolean verify(char[] password, String encoded) {
        try {
            String[] p = encoded.split(":");
            return MessageDigest.isEqual(Base64.getDecoder().decode(p[2]),
                derive(password, Base64.getDecoder().decode(p[1]), Integer.parseInt(p[0])));
        } catch (RuntimeException e) { return false; }
    }
    private static byte[] derive(char[] password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, 256);
        try { return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded(); }
        catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
        finally { spec.clearPassword(); }
    }
}
