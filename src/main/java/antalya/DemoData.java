package antalya;
import java.sql.*;

/** Seed only a fresh database. All accounts and products are fictional demo data. */
public final class DemoData {
    private DemoData() {}
    public static void seed(Database db)throws Exception {
        try(Connection c=db.open();Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT COUNT(*) FROM users")){r.next();if(r.getInt(1)>0)return;}
        try(Connection c=db.open()){c.setAutoCommit(false);try {
            for(String[] u:new String[][]{{"admin","Admin@123","ADMIN"},{"manager","Manager@123","MANAGER"},{"cashier","Cashier@123","CASHIER"}}) {
                try(PreparedStatement p=c.prepareStatement("INSERT INTO users(username,password_hash,role) VALUES(?,?,?)")) {
                    p.setString(1,u[0]);p.setString(2,Passwords.hash(u[1].toCharArray()));p.setString(3,u[2]);p.executeUpdate();
                }
            }c.commit();
        }catch(Exception e){c.rollback();throw e;}}
        StoreService service=new StoreService(db);service.login("admin","Admin@123".toCharArray());
        String[][] samples={{"TS-BLK-M","Essential T-Shirt","M","Black","299.00","30","100000001"},{"TS-WHT-L","Essential T-Shirt","L","White","299.00","24","100000002"},{"JN-NVY-32","Classic Jeans","32","Navy","749.00","18","100000003"},{"SH-BLU-L","Oxford Shirt","L","Blue","599.00","16","100000004"},{"HD-GRY-XL","Cotton Hoodie","XL","Grey","899.00","12","100000005"},{"JK-BLK-L","Urban Jacket","L","Black","1299.00","8","100000006"},{"TR-BEG-34","Chino Trousers","34","Beige","699.00","14","100000007"},{"PO-GRN-M","Polo Shirt","M","Green","449.00","4","100000008"}};
        for(String[] p:samples)service.saveProduct(0,p[0],p[1],p[2],p[3],StoreService.money(p[4]),Integer.parseInt(p[5]),p[6],true);
        // A real demonstration invoice and partial return, created through the same business rules.
        long sale=service.sell(java.util.List.of(new Models.CartLine(1,2),new Models.CartLine(3,1)),"CASH");
        long item=((Number)service.invoiceItems(sale).get(0)[0]).longValue();
        service.returnItem(item,1,"Demo: size exchange requested");service.logout();
    }
}
