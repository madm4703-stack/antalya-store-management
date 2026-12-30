package antalya;

/** Immutable domain objects. Currency is stored as integer piastres, never floating point. */
public final class Models {
    private Models() {}
    public enum Role { ADMIN, MANAGER, CASHIER }
    public record User(long id, String username, Role role) {}
    public record Product(long id, String code, String name, String size, String color,
                          long priceCents, int quantity, String barcode, boolean active) {}
    public record CartLine(long productId, int quantity) {}
    public record DailyReport(String day, long invoices, long grossCents, long refundsCents,
                              long netCents, long unitsSold, long unitsReturned) {}
}
