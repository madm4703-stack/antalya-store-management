package antalya;
import javax.swing.*;
import java.nio.file.*;
import java.awt.*;

public final class App {
    public static Path home() { return Path.of(System.getProperty("antalya.home", ".")).toAbsolutePath().normalize(); }
    public static void main(String[] args) throws Exception {
        Database db=new Database(Path.of(System.getProperty("antalya.db",home().resolve("data/antalya.db").toString())));
        db.initialize();DemoData.seed(db);
        if(args.length>0 && args[0].equals("--init")){System.out.println("Demo database ready: "+db.path());return;}
        if(GraphicsEnvironment.isHeadless()){System.err.println("A graphical desktop is required. Use --init to initialize data only.");System.exit(1);}
        com.formdev.flatlaf.FlatLightLaf.setup();
        UIManager.put("Button.arc",12);UIManager.put("Component.arc",10);UIManager.put("TextComponent.arc",10);
        UIManager.put("Table.rowHeight",34);UIManager.put("defaultFont",new Font("SansSerif",Font.PLAIN,14));
        SwingUtilities.invokeLater(()->new StoreFrame(new StoreService(db)).setVisible(true));
    }
}
