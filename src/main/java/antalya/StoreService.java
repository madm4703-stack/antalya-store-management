package antalya;
import antalya.Models.*;
import java.math.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

/** Business rules live here; the Swing UI cannot bypass permission checks. */
public final class StoreService {
    private final Database db;
    private User session;
    public StoreService(Database db) { this.db = db; }
    public User currentUser() { return session; }
    public void logout() { session = null; }
    private User require(Role... roles) {
        if(session == null || !Arrays.asList(roles).contains(session.role()))
            throw new SecurityException("Your role is not allowed to perform this action.");
        return session;
    }
    private User signedIn() { return require(Role.ADMIN, Role.MANAGER, Role.CASHIER); }
    public User login(String username, char[] password) throws SQLException {
        session=null;
        try(Connection c=db.open(); PreparedStatement p=c.prepareStatement("SELECT * FROM users WHERE username=? AND active=1")) {
            p.setString(1,username.trim());
            try(ResultSet r=p.executeQuery()) {
                if(r.next() && Passwords.verify(password,r.getString("password_hash")))
                    session=new User(r.getLong("id"),r.getString("username"),Role.valueOf(r.getString("role")));
            }
        } finally { Arrays.fill(password,'\0'); }
        if(session==null) throw new SecurityException("Invalid username or password.");
        return session;
    }
    public static long money(String input) {
        long cents;
        try { cents=new BigDecimal(input.trim()).movePointRight(2).longValueExact(); }
        catch (ArithmeticException | NumberFormatException e) { throw new IllegalArgumentException("Enter a valid price with at most two decimal places."); }
        if(cents<=0 || cents>100_000_000) throw new IllegalArgumentException("Price must be 0.01 to 1,000,000.00 EGP.");
        return cents;
    }
    public static String egp(long cents) { return BigDecimal.valueOf(cents,2).toPlainString(); }
    private static String text(String v,String field) {
        if(v==null || v.isBlank() || v.trim().length()>160) throw new IllegalArgumentException(field+" is required (max 160 characters).");
        return v.trim();
    }
    public List<Product> products(String search,boolean includeInactive) throws SQLException {
        signedIn();
        String sql="SELECT * FROM products WHERE (?=1 OR active=1) AND (name LIKE ? OR code LIKE ? OR barcode LIKE ?) ORDER BY id DESC";
        List<Product> out=new ArrayList<>();
        try(Connection c=db.open();PreparedStatement p=c.prepareStatement(sql)) {
            p.setInt(1,includeInactive?1:0);for(int i=2;i<=4;i++)p.setString(i,"%"+search+"%");
            try(ResultSet r=p.executeQuery()){while(r.next())out.add(product(r));}
        }return out;
    }
    private Product product(ResultSet r)throws SQLException {
        return new Product(r.getLong("id"),r.getString("code"),r.getString("name"),r.getString("size"),r.getString("color"),r.getLong("price_cents"),r.getInt("quantity"),r.getString("barcode"),r.getInt("active")==1);
    }
    public long saveProduct(long id,String code,String name,String size,String color,long cents,int opening,String barcode,boolean active)throws SQLException {
        User u=require(Role.ADMIN,Role.MANAGER);
        code=text(code,"Code");name=text(name,"Name");size=text(size,"Size");color=text(color,"Color");barcode=text(barcode,"Barcode");
        if(cents<=0 || cents>100_000_000 || opening<0 || opening>1_000_000)throw new IllegalArgumentException("Invalid price or opening stock.");
        try(Connection c=db.open()) {
            c.setAutoCommit(false);
            try {
                if(id==0) {
                    try(PreparedStatement p=c.prepareStatement("INSERT INTO products(code,name,size,color,price_cents,quantity,barcode,active) VALUES(?,?,?,?,?,?,?,?)")) {
                        p.setString(1,code);p.setString(2,name);p.setString(3,size);p.setString(4,color);p.setLong(5,cents);p.setInt(6,opening);p.setString(7,barcode);p.setInt(8,active?1:0);p.executeUpdate();
                    }id=lastId(c);
                    if(opening>0)movement(c,id,u.id(),opening,"OPENING","Opening stock");
                }else {
                    try(PreparedStatement p=c.prepareStatement("UPDATE products SET code=?,name=?,size=?,color=?,price_cents=?,barcode=?,active=? WHERE id=?")) {
                        p.setString(1,code);p.setString(2,name);p.setString(3,size);p.setString(4,color);p.setLong(5,cents);p.setString(6,barcode);p.setInt(7,active?1:0);p.setLong(8,id);
                        if(p.executeUpdate()!=1)throw new IllegalArgumentException("Product no longer exists.");
                    }
                }c.commit();return id;
            }catch(SQLException|RuntimeException e){c.rollback();throw e;}
        }
    }
    public void adjustStock(long productId,int delta,String reason)throws SQLException {
        User u=require(Role.ADMIN,Role.MANAGER);reason=text(reason,"Reason");
        if(delta==0 || Math.abs((long)delta)>1_000_000)throw new IllegalArgumentException("Enter a nonzero adjustment up to 1,000,000 units.");
        try(Connection c=db.open()){c.setAutoCommit(false);try {
            try(PreparedStatement p=c.prepareStatement("UPDATE products SET quantity=quantity+? WHERE id=? AND quantity+? BETWEEN 0 AND 1000000")) {
                p.setInt(1,delta);p.setLong(2,productId);p.setInt(3,delta);
                if(p.executeUpdate()!=1)throw new IllegalArgumentException("Adjustment would create invalid stock.");
            }movement(c,productId,u.id(),delta,"ADJUSTMENT",reason);c.commit();
        }catch(SQLException|RuntimeException e){c.rollback();throw e;}}
    }
    public long sell(List<CartLine> lines,String payment)throws SQLException {
        User u=signedIn();
        if(!List.of("CASH","CARD","INSTAPAY","WALLET").contains(payment))throw new IllegalArgumentException("Invalid payment method.");
        if(lines.isEmpty())throw new IllegalArgumentException("Cart is empty.");
        // Aggregate repeated scans before checking availability.
        Map<Long,Integer> quantities=new LinkedHashMap<>();
        for(CartLine l:lines){if(l.quantity()<=0 || l.quantity()>1_000_000)throw new IllegalArgumentException("Invalid quantity.");quantities.merge(l.productId(),l.quantity(),Math::addExact);}
        try(Connection c=db.open()){c.setAutoCommit(false);try {
            long total=0;
            List<Product> products=new ArrayList<>();
            // Reserve stock first: this is an atomic guarded UPDATE, not a read/check/write race.
            for(var e:quantities.entrySet()) {
                try(PreparedStatement p=c.prepareStatement("UPDATE products SET quantity=quantity-? WHERE id=? AND active=1 AND quantity>=?")) {
                    p.setInt(1,e.getValue());p.setLong(2,e.getKey());p.setInt(3,e.getValue());
                    if(p.executeUpdate()!=1)throw new IllegalArgumentException("Insufficient stock or inactive product: "+e.getKey());
                }
                try(PreparedStatement p=c.prepareStatement("SELECT * FROM products WHERE id=?")) {
                    p.setLong(1,e.getKey());try(ResultSet r=p.executeQuery()){r.next();Product v=product(r);products.add(v);total=Math.addExact(total,Math.multiplyExact(v.priceCents(),e.getValue()));}
                }
            }
            try(PreparedStatement p=c.prepareStatement("INSERT INTO sales(user_id,payment_method,total_cents) VALUES(?,?,?)")) {
                p.setLong(1,u.id());p.setString(2,payment);p.setLong(3,total);p.executeUpdate();
            }long saleId=lastId(c);
            for(Product v:products) {
                int qty=quantities.get(v.id());
                try(PreparedStatement p=c.prepareStatement("INSERT INTO sale_items(sale_id,product_id,product_label,quantity,unit_price_cents) VALUES(?,?,?,?,?)")) {
                    p.setLong(1,saleId);p.setLong(2,v.id());p.setString(3,v.name()+" / "+v.size()+" / "+v.color());p.setInt(4,qty);p.setLong(5,v.priceCents());p.executeUpdate();
                }movement(c,v.id(),u.id(),-qty,"SALE","Invoice #"+saleId);
            }c.commit();return saleId;
        }catch(SQLException|RuntimeException e){c.rollback();throw e;}}
    }
    public long returnItem(long itemId,int qty,String reason)throws SQLException {
        User u=signedIn();reason=text(reason,"Return reason");if(qty<=0)throw new IllegalArgumentException("Quantity must be positive.");
        try(Connection c=db.open()){c.setAutoCommit(false);try {
            long productId,price,saleId;int remaining;
            try(PreparedStatement p=c.prepareStatement("SELECT i.*,i.quantity-COALESCE((SELECT SUM(quantity) FROM returns WHERE sale_item_id=i.id),0) AS remaining FROM sale_items i WHERE i.id=?")) {
                p.setLong(1,itemId);try(ResultSet r=p.executeQuery()) {
                    if(!r.next())throw new IllegalArgumentException("Invoice item not found.");
                    productId=r.getLong("product_id");price=r.getLong("unit_price_cents");saleId=r.getLong("sale_id");remaining=r.getInt("remaining");
                }
            }if(qty>remaining)throw new IllegalArgumentException("Return exceeds remaining returnable quantity: "+remaining);
            long refund=Math.multiplyExact(price,qty);
            try(PreparedStatement p=c.prepareStatement("INSERT INTO returns(sale_item_id,user_id,quantity,refund_cents,reason) VALUES(?,?,?,?,?)")) {
                p.setLong(1,itemId);p.setLong(2,u.id());p.setInt(3,qty);p.setLong(4,refund);p.setString(5,reason);p.executeUpdate();
            }
            try(PreparedStatement p=c.prepareStatement("UPDATE products SET quantity=quantity+? WHERE id=?")){p.setInt(1,qty);p.setLong(2,productId);p.executeUpdate();}
            movement(c,productId,u.id(),qty,"RETURN","Invoice #"+saleId+": "+reason);c.commit();return refund;
        }catch(SQLException|RuntimeException e){c.rollback();throw e;}}
    }
    public List<Object[]> invoiceItems(long saleId)throws SQLException {
        signedIn();List<Object[]> out=new ArrayList<>();
        try(Connection c=db.open();PreparedStatement p=c.prepareStatement("SELECT i.*, COALESCE((SELECT SUM(quantity) FROM returns WHERE sale_item_id=i.id),0) AS returned FROM sale_items i WHERE sale_id=?")) {
            p.setLong(1,saleId);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Object[]{r.getLong("id"),r.getString("product_label"),r.getInt("quantity"),egp(r.getLong("unit_price_cents")),r.getInt("returned"),r.getInt("quantity")-r.getInt("returned")});}
        }return out;
    }
    public List<Object[]> sales(String day)throws SQLException {
        signedIn();LocalDate.parse(day);List<Object[]> out=new ArrayList<>();
        try(Connection c=db.open();PreparedStatement p=c.prepareStatement("SELECT s.*,u.username FROM sales s JOIN users u ON u.id=s.user_id WHERE substr(s.sold_at,1,10)=? ORDER BY s.id DESC")) {
            p.setString(1,day);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Object[]{r.getLong("id"),r.getString("sold_at"),r.getString("username"),r.getString("payment_method"),egp(r.getLong("total_cents"))});}
        }return out;
    }
    public DailyReport report(String day)throws SQLException {
        require(Role.ADMIN,Role.MANAGER);LocalDate.parse(day);
        try(Connection c=db.open()) {
            long invoices=scalar(c,"SELECT COUNT(*) FROM sales WHERE substr(sold_at,1,10)=?",day);
            long gross=scalar(c,"SELECT COALESCE(SUM(total_cents),0) FROM sales WHERE substr(sold_at,1,10)=?",day);
            long refunds=scalar(c,"SELECT COALESCE(SUM(refund_cents),0) FROM returns WHERE substr(returned_at,1,10)=?",day);
            long sold=scalar(c,"SELECT COALESCE(SUM(i.quantity),0) FROM sale_items i JOIN sales s ON s.id=i.sale_id WHERE substr(s.sold_at,1,10)=?",day);
            long returned=scalar(c,"SELECT COALESCE(SUM(quantity),0) FROM returns WHERE substr(returned_at,1,10)=?",day);
            return new DailyReport(day,invoices,gross,refunds,gross-refunds,sold,returned);
        }
    }
    public List<Object[]> movements()throws SQLException {
        require(Role.ADMIN,Role.MANAGER);List<Object[]> out=new ArrayList<>();
        try(Connection c=db.open();Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT m.id,p.code,m.delta,m.movement_type,m.note,u.username,m.created_at FROM stock_movements m JOIN products p ON p.id=m.product_id JOIN users u ON u.id=m.user_id ORDER BY m.id DESC LIMIT 500")) {
            while(r.next()){Object[] a=new Object[7];for(int i=0;i<7;i++)a[i]=r.getObject(i+1);out.add(a);}
        }return out;
    }
    public List<Object[]> users()throws SQLException {
        require(Role.ADMIN);List<Object[]> out=new ArrayList<>();
        try(Connection c=db.open();Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT id,username,role,active FROM users ORDER BY id")){while(r.next())out.add(new Object[]{r.getLong(1),r.getString(2),r.getString(3),r.getInt(4)});}return out;
    }
    public void addUser(String name,char[] password,Role role)throws SQLException {
        require(Role.ADMIN);name=text(name,"Username");
        try{if(password.length<8)throw new IllegalArgumentException("Use at least 8 password characters.");
            try(Connection c=db.open();PreparedStatement p=c.prepareStatement("INSERT INTO users(username,password_hash,role) VALUES(?,?,?)")) {
                p.setString(1,name);p.setString(2,Passwords.hash(password));p.setString(3,role.name());p.executeUpdate();
            }
        }finally{Arrays.fill(password,'\0');}
    }
    public void changePassword(char[] oldPassword,char[] newPassword)throws SQLException {
        User u=signedIn();
        try(Connection c=db.open()) {
            try(PreparedStatement p=c.prepareStatement("SELECT password_hash FROM users WHERE id=?")) {
                p.setLong(1,u.id());try(ResultSet r=p.executeQuery()){if(!r.next()||!Passwords.verify(oldPassword,r.getString(1)))throw new SecurityException("Current password is incorrect.");}
            }
            if(newPassword.length<8)throw new IllegalArgumentException("Use at least 8 password characters.");
            try(PreparedStatement p=c.prepareStatement("UPDATE users SET password_hash=? WHERE id=?")){p.setString(1,Passwords.hash(newPassword));p.setLong(2,u.id());p.executeUpdate();}
        }finally{Arrays.fill(oldPassword,'\0');Arrays.fill(newPassword,'\0');}
    }
    private long scalar(Connection c,String sql,String day)throws SQLException {
        try(PreparedStatement p=c.prepareStatement(sql)){p.setString(1,day);try(ResultSet r=p.executeQuery()){r.next();return r.getLong(1);}}
    }
    private static long lastId(Connection c)throws SQLException {
        try(Statement s=c.createStatement();ResultSet r=s.executeQuery("SELECT last_insert_rowid()")){r.next();return r.getLong(1);}
    }
    private void movement(Connection c,long pid,long uid,int delta,String type,String note)throws SQLException {
        try(PreparedStatement p=c.prepareStatement("INSERT INTO stock_movements(product_id,user_id,delta,movement_type,note) VALUES(?,?,?,?,?)")) {
            p.setLong(1,pid);p.setLong(2,uid);p.setInt(3,delta);p.setString(4,type);p.setString(5,note);p.executeUpdate();
        }
    }
}
