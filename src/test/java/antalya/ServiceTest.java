package antalya;
import antalya.Models.*;
import java.nio.file.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Dependency-free integration tests against a temporary, real SQLite file. */
public final class ServiceTest {
    private static int passed;
    private static void check(boolean v,String label){if(!v)throw new AssertionError(label);System.out.println("PASS "+(++passed)+": "+label);}
    @FunctionalInterface interface Action {void run()throws Exception;}
    private static void rejects(Action a,String label)throws Exception{boolean failed=false;try{a.run();}catch(SQLException|IllegalArgumentException|SecurityException e){failed=true;}check(failed,label);}
    private static Product product(StoreService s,long id)throws Exception{return s.products("",true).stream().filter(v->v.id()==id).findFirst().orElseThrow();}
    public static void main(String[] args)throws Exception {
        Path dir=Files.createTempDirectory("antalya-test-");Database db=new Database(dir.resolve("integration.db"));db.initialize();DemoData.seed(db);StoreService s=new StoreService(db);
        rejects(()->s.products("",true),"Unauthenticated read denied");
        rejects(()->s.login("admin","wrong".toCharArray()),"Wrong password rejected");
        check(s.login("admin","Admin@123".toCharArray()).role()==Role.ADMIN,"Admin login");
        check(s.products("",true).size()==8,"Eight seeded variants");
        check(product(s,1).quantity()==29 && product(s,3).quantity()==17,"Demo sale and return update stock");
        String today=LocalDate.now().toString();DailyReport base=s.report(today);
        check(base.invoices()==1 && base.grossCents()==134700 && base.refundsCents()==29900 && base.netCents()==104800,"Seed report reconciles");
        long p=s.saveProduct(0,"TEST","Test shirt","M","Black",12345,10,"TEST-BARCODE",true);
        check(product(s,p).quantity()==10,"Add product and persist opening stock");
        rejects(()->s.saveProduct(0,"TEST","Duplicate","M","Red",10000,5,"OTHER",true),"Duplicate code rejected");
        rejects(()->s.saveProduct(0,"OTHER","Duplicate","M","Red",10000,5,"TEST-BARCODE",true),"Duplicate barcode rejected");
        rejects(()->s.saveProduct(0,"NEG","Negative","M","Red",100,-1,"NEG",true),"Negative opening stock rejected");
        rejects(()->StoreService.money("1.001"),"Fraction of piastre rejected");
        check(StoreService.money("123.45")==12345,"Exact decimal-to-cents conversion");
        long sale=s.sell(List.of(new CartLine(p,2),new CartLine(p,1)),"CARD");
        check(product(s,p).quantity()==7,"Sale decrements merged quantity by three");
        List<Object[]> items=s.invoiceItems(sale);check(items.size()==1 && ((Number)items.get(0)[2]).intValue()==3,"Duplicate scans consolidate into one invoice line");
        long item=((Number)items.get(0)[0]).longValue();
        rejects(()->s.sell(List.of(new CartLine(p,8)),"CASH"),"Overselling rejected");
        check(product(s,p).quantity()==7,"Overselling leaves stock unchanged");
        rejects(()->s.sell(List.of(new CartLine(p,1),new CartLine(999999,1)),"CASH"),"Invalid second item aborts checkout");
        check(product(s,p).quantity()==7 && s.report(today).invoices()==base.invoices()+1,"Failed checkout rolls back earlier stock reservation and invoice");
        rejects(()->s.sell(List.of(),"CASH"),"Empty cart rejected");
        rejects(()->s.sell(List.of(new CartLine(p,0)),"CASH"),"Zero sale quantity rejected");
        rejects(()->s.sell(List.of(new CartLine(p,1)),"CREDIT"),"Unknown payment rejected");
        s.saveProduct(p,"TEST","Renamed shirt","M","Black",15000,0,"TEST-BARCODE",true);
        check(s.invoiceItems(sale).get(0)[1].toString().startsWith("Test shirt") && s.invoiceItems(sale).get(0)[3].equals("123.45"),"Invoice retains name and price snapshot after edit");
        check(s.returnItem(item,2,"Wrong size")==24690,"Partial return refunds original selling price");
        check(product(s,p).quantity()==9,"Return restores two units");
        rejects(()->s.returnItem(item,2,"Too many"),"Cumulative excess return rejected");
        check(product(s,p).quantity()==9,"Rejected return leaves stock unchanged");
        check(s.returnItem(item,1,"Remaining piece")==12345 && product(s,p).quantity()==10,"Final eligible return restores opening balance");
        rejects(()->s.returnItem(item,1,"Again"),"Fully returned line cannot be returned twice");
        rejects(()->s.returnItem(item,0,"Zero"),"Zero return quantity rejected");
        s.adjustStock(p,5,"Delivery");check(product(s,p).quantity()==15,"Positive stock adjustment");
        s.adjustStock(p,-2,"Damaged");check(product(s,p).quantity()==13,"Negative stock adjustment");
        rejects(()->s.adjustStock(p,-14,"Invalid"),"Negative stock prevented");
        rejects(()->s.adjustStock(p,1,""),"Adjustment reason required");
        s.saveProduct(p,"TEST","Renamed shirt","M","Black",15000,0,"TEST-BARCODE",false);
        rejects(()->s.sell(List.of(new CartLine(p,1)),"CASH"),"Inactive product cannot be sold");
        check(s.products("TEST-BARCODE",false).isEmpty(),"Inactive product hidden from active catalog");
        DailyReport report=s.report(today);check(report.grossCents()==base.grossCents()+37035 && report.refundsCents()==base.refundsCents()+37035 && report.netCents()==base.netCents(),"Gross minus refunds equals net after full return");
        check(s.report("2000-01-01").netCents()==0,"Empty historical day report");
        // Move an invoice to a different day to verify refund-day accounting.
        try(Connection c=db.open();PreparedStatement q=c.prepareStatement("UPDATE sales SET sold_at='2000-01-02 10:00:00' WHERE id=?")){q.setLong(1,sale);q.executeUpdate();}
        check(s.report("2000-01-02").grossCents()==37035 && s.report("2000-01-02").refundsCents()==0,"Historical invoice counted on sale date only");
        check(s.report(today).refundsCents()==base.refundsCents()+37035,"Refund counted on return date");
        s.addUser("testcashier","Temporary@123".toCharArray(),Role.CASHIER);check(s.users().size()==4,"Admin creates account");
        s.logout();check(s.login("manager","Manager@123".toCharArray()).role()==Role.MANAGER,"Manager login");
        check(s.report(today)!=null,"Manager can read reports");
        rejects(()->s.addUser("forbidden","Password123".toCharArray(),Role.ADMIN),"Manager cannot manage users");
        s.logout();check(s.login("cashier","Cashier@123".toCharArray()).role()==Role.CASHIER,"Cashier login");
        rejects(()->s.saveProduct(0,"NO","No","M","Red",100,1,"NO",true),"Cashier cannot add products");
        rejects(()->s.adjustStock(1,1,"No"),"Cashier cannot adjust inventory");
        rejects(()->s.report(today),"Cashier cannot view management reports");
        long cs=s.sell(List.of(new CartLine(2,1)),"INSTAPAY");check(cs>sale,"Cashier can sell");
        long ci=((Number)s.invoiceItems(cs).get(0)[0]).longValue();check(s.returnItem(ci,1,"Cashier test")==29900,"Cashier can process invoice-linked return");
        rejects(()->s.changePassword("wrong".toCharArray(),"Changed@123".toCharArray()),"Password change validates current password");
        s.changePassword("Cashier@123".toCharArray(),"Changed@123".toCharArray());s.logout();
        rejects(()->s.login("cashier","Cashier@123".toCharArray()),"Old password no longer valid");
        check(s.login("cashier","Changed@123".toCharArray())!=null,"Changed password authenticates");
        StoreService reopened=new StoreService(new Database(db.path()));reopened.login("admin","Admin@123".toCharArray());check(product(reopened,p).quantity()==13,"Inventory persists across service restart");
        try(Connection c=db.open();Statement q=c.createStatement()) {
            rejects(()->q.executeUpdate("INSERT INTO sales(user_id,payment_method,total_cents) VALUES(999999,'CASH',100)"),"Foreign key rejects unknown user");
            try(ResultSet r=q.executeQuery("SELECT COUNT(*) FROM products p WHERE p.quantity<>COALESCE((SELECT SUM(delta) FROM stock_movements m WHERE m.product_id=p.id),0)")){r.next();check(r.getInt(1)==0,"Every product balance matches full movement ledger");}
            try(ResultSet r=q.executeQuery("PRAGMA foreign_key_check")){check(!r.next(),"Foreign key integrity check");}
            try(ResultSet r=q.executeQuery("PRAGMA integrity_check")){r.next();check(r.getString(1).equals("ok"),"SQLite integrity check");}
            try(ResultSet r=q.executeQuery("SELECT password_hash FROM users WHERE username='admin'")){r.next();check(!r.getString(1).contains("Admin@123"),"Password is not stored as plaintext");}
        }
        System.out.println("RESULT: "+passed+" checks passed. Temporary database: "+db.path());
    }
}
