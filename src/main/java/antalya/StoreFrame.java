package antalya;
import antalya.Models.*;
import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;
import java.util.List;

/** Swing presentation layer. No SQL here: all mutations go through StoreService. */
public final class StoreFrame extends JFrame {
    private final StoreService service;
    private final Color navy=new Color(20,34,52),gold=new Color(174,125,56),bg=new Color(244,246,249);
    private JPanel workspace;
    private final List<CartLine> cart=new ArrayList<>();
    private List<Product> catalog=List.of();
    private JTable productTable,cartTable,invoiceTable;
    private JTextField search,dateField,invoiceId;
    private JLabel cartTotal;
    private JComboBox<String> payment;
    private String currentPage="Overview";
    public StoreFrame(StoreService service) {
        super("ANTALYA | Clothing Store Management");this.service=service;
        setDefaultCloseOperation(EXIT_ON_CLOSE);setMinimumSize(new Dimension(1040,700));setSize(1220,790);setLocationRelativeTo(null);loginPage();
    }
    private JButton button(String title,Runnable action) {
        JButton b=new JButton(title);b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.addActionListener(e->run(action));return b;
    }
    private void run(Runnable task) {
        try{task.run();}catch(Exception e){error(e);}
    }
    private void error(Exception e) {
        String message=e.getMessage();
        if(message!=null && message.contains("UNIQUE constraint"))message="Code, barcode or username already exists. Use a unique value.";
        JOptionPane.showMessageDialog(this,message==null?e.toString():message,"Action could not be completed",JOptionPane.ERROR_MESSAGE);
    }
    @FunctionalInterface private interface Work { void execute()throws Exception; }
    private void attempt(Work w){try{w.execute();}catch(Exception e){error(e);}}
    private JPanel panel(){JPanel p=new JPanel(new BorderLayout(16,16));p.setBackground(bg);p.setBorder(BorderFactory.createEmptyBorder(24,26,24,26));return p;}
    private JLabel title(String text){JLabel l=new JLabel(text);l.setFont(l.getFont().deriveFont(Font.BOLD,26));l.setForeground(navy);return l;}
    private JPanel row(Component... components){JPanel p=new JPanel(new FlowLayout(FlowLayout.LEFT,10,4));p.setOpaque(false);for(Component c:components)p.add(c);return p;}
    private JTable table(String... columns) {
        JTable t=new JTable(new DefaultTableModel(columns,0){public boolean isCellEditable(int r,int c){return false;}});
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);t.setAutoCreateRowSorter(true);t.setRowHeight(34);t.getTableHeader().setReorderingAllowed(false);t.setFillsViewportHeight(true);return t;
    }
    private void rows(JTable t,List<Object[]> values){DefaultTableModel m=(DefaultTableModel)t.getModel();m.setRowCount(0);for(Object[] a:values)m.addRow(a);}
    private long selected(JTable t,int col){int r=t.getSelectedRow();if(r<0)throw new IllegalArgumentException("Select a row first.");return ((Number)t.getValueAt(r,col)).longValue();}
    private void loginPage() {
        JPanel outer=new JPanel(new GridBagLayout());outer.setBackground(navy);
        JPanel card=new JPanel(new BorderLayout(12,24));card.setBorder(BorderFactory.createEmptyBorder(34,40,34,40));
        JLabel brand=title("ANTALYA");brand.setForeground(gold);
        JPanel heading=new JPanel(new GridLayout(3,1,0,8));heading.add(brand);heading.add(new JLabel("Clothing Store Management System"));heading.add(new JLabel("Sign in to your workspace"));card.add(heading,BorderLayout.NORTH);
        JTextField user=new JTextField(22);user.setName("login.username");JPasswordField pass=new JPasswordField(22);pass.setName("login.password");
        JPanel fields=new JPanel(new GridLayout(4,1,0,8));fields.add(new JLabel("Username"));fields.add(user);fields.add(new JLabel("Password"));fields.add(pass);card.add(fields);
        JButton sign=button("Sign in",()->attempt(()->{service.login(user.getText(),pass.getPassword());pass.setText("");cart.clear();shell();}));sign.setName("login.submit");
        JPanel foot=new JPanel(new GridLayout(3,1,0,12));foot.add(sign);foot.add(new JLabel("University edition  |  Java 21 + SQLite"));foot.add(new JLabel("Demo accounts are listed in README.md"));card.add(foot,BorderLayout.SOUTH);outer.add(card);setContentPane(outer);getRootPane().setDefaultButton(sign);revalidate();repaint();
    }
    private void shell() {
        JPanel root=new JPanel(new BorderLayout());JPanel nav=new JPanel();nav.setLayout(new BoxLayout(nav,BoxLayout.Y_AXIS));nav.setBackground(navy);nav.setBorder(BorderFactory.createEmptyBorder(28,18,22,18));nav.setPreferredSize(new Dimension(220,0));
        JLabel logo=title("ANTALYA");logo.setForeground(new Color(224,185,120));nav.add(logo);nav.add(Box.createVerticalStrut(9));
        JLabel role=new JLabel(service.currentUser().username()+" / "+service.currentUser().role());role.setForeground(Color.WHITE);nav.add(role);nav.add(Box.createVerticalStrut(30));
        List<String> pages=new ArrayList<>();if(service.currentUser().role()!=Role.CASHIER)pages.add("Overview");pages.addAll(List.of("Products","Point of Sale","Invoices & Returns"));
        if(service.currentUser().role()!=Role.CASHIER)pages.addAll(List.of("Stock Ledger","Daily Reports"));if(service.currentUser().role()==Role.ADMIN)pages.add("User Accounts");pages.add("Team Members");
        for(String name:pages){JButton b=button(name,()->showPage(name));b.setName("nav."+name);b.setMaximumSize(new Dimension(185,42));b.setAlignmentX(LEFT_ALIGNMENT);nav.add(b);nav.add(Box.createVerticalStrut(9));}
        nav.add(Box.createVerticalGlue());JButton password=button("Change password",this::passwordDialog);password.setAlignmentX(LEFT_ALIGNMENT);nav.add(password);nav.add(Box.createVerticalStrut(10));
        JButton logout=button("Sign out",()->{if(!cart.isEmpty()&&JOptionPane.showConfirmDialog(this,"Discard the current cart?","Sign out",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;service.logout();cart.clear();loginPage();});logout.setAlignmentX(LEFT_ALIGNMENT);nav.add(logout);
        workspace=new JPanel(new BorderLayout());root.add(nav,BorderLayout.WEST);root.add(workspace);setContentPane(root);getRootPane().setDefaultButton(null);showPage(pages.get(0));revalidate();repaint();
    }
    private void showPage(String name){currentPage=name;attempt(()->{
        JPanel p=switch(name){case "Overview"->overview();case "Products"->productsPage();case "Point of Sale"->posPage();case "Invoices & Returns"->invoicesPage();case "Stock Ledger"->ledgerPage();case "Daily Reports"->reportsPage();case "User Accounts"->usersPage();default->teamPage();};
        workspace.removeAll();workspace.add(p);workspace.revalidate();workspace.repaint();
    });}
    private JPanel overview()throws Exception {
        JPanel p=panel();p.add(title("Store overview"),BorderLayout.NORTH);DailyReport d=service.report(LocalDate.now().toString());List<Product> stock=service.products("",false);
        JPanel body=new JPanel(new BorderLayout(12,25));body.setOpaque(false);JPanel cards=new JPanel(new GridLayout(1,3,16,0));cards.setOpaque(false);
        cards.add(metric("NET SALES TODAY",StoreService.egp(d.netCents())+" EGP"));cards.add(metric("INVOICES TODAY",""+d.invoices()));cards.add(metric("UNITS IN STOCK",""+stock.stream().mapToInt(Product::quantity).sum()));body.add(cards,BorderLayout.NORTH);
        JTable low=table("Code","Product","Size","Color","Stock");List<Object[]> vals=new ArrayList<>();for(Product v:stock)if(v.quantity()<=5)vals.add(new Object[]{v.code(),v.name(),v.size(),v.color(),v.quantity()});rows(low,vals);
        JPanel lp=new JPanel(new BorderLayout(8,12));lp.setOpaque(false);lp.add(new JLabel("LOW STOCK  |  5 units or fewer"),BorderLayout.NORTH);lp.add(new JScrollPane(low));body.add(lp);body.add(new JLabel("Single-store desktop edition  |  All amounts in EGP  |  "+LocalDate.now()),BorderLayout.SOUTH);p.add(body);p.add(button("Refresh overview",()->showPage("Overview")),BorderLayout.SOUTH);return p;
    }
    private JPanel metric(String label,String value){JPanel p=new JPanel(new GridLayout(2,1,0,10));p.setBackground(Color.WHITE);p.setBorder(BorderFactory.createEmptyBorder(24,20,24,20));p.add(new JLabel(label));JLabel v=title(value);v.setFont(v.getFont().deriveFont(23f));p.add(v);return p;}
    private JPanel productsPage()throws Exception {
        JPanel p=panel();search=new JTextField(22);JCheckBox inactive=new JCheckBox("Include inactive");
        JPanel top=new JPanel(new BorderLayout(10,14));top.setOpaque(false);top.add(title("Product catalog"),BorderLayout.NORTH);top.add(row(search,button("Search",()->attempt(()->loadProducts(inactive.isSelected()))),inactive));p.add(top,BorderLayout.NORTH);
        productTable=table("ID","Code","Name","Size","Color","Price EGP","Stock","Barcode","Active");productTable.setName("products.table");int[] widths={40,115,205,45,65,85,50,130,50};for(int i=0;i<widths.length;i++)productTable.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);p.add(new JScrollPane(productTable));
        boolean canEdit=service.currentUser().role()!=Role.CASHIER;JPanel actions=row();
        if(canEdit){actions.add(button("Add product",()->productDialog(null)));actions.add(button("Edit selected",()->attempt(()->productDialog(selectedProduct()))));actions.add(button("Adjust stock",this::adjustDialog));}
        actions.add(new JLabel("One row = one size/color variant. Deactivate to keep sales history."));p.add(actions,BorderLayout.SOUTH);loadProducts(false);search.addActionListener(e->attempt(()->loadProducts(inactive.isSelected())));return p;
    }
    private void loadProducts(boolean all)throws Exception {catalog=service.products(search.getText(),all);List<Object[]> a=new ArrayList<>();for(Product v:catalog)a.add(new Object[]{v.id(),v.code(),v.name(),v.size(),v.color(),StoreService.egp(v.priceCents()),v.quantity(),v.barcode(),v.active()?"Yes":"No"});rows(productTable,a);}
    private Product selectedProduct(){long id=selected(productTable,0);return catalog.stream().filter(v->v.id()==id).findFirst().orElseThrow();}
    private void productDialog(Product v) {
        JTextField code=new JTextField(v==null?"":v.code()),name=new JTextField(v==null?"":v.name()),size=new JTextField(v==null?"M":v.size()),color=new JTextField(v==null?"":v.color()),price=new JTextField(v==null?"":StoreService.egp(v.priceCents())),qty=new JTextField(v==null?"0":""+v.quantity()),barcode=new JTextField(v==null?"AT"+UUID.randomUUID().toString().replace("-","").substring(0,12).toUpperCase():v.barcode());
        qty.setEnabled(v==null);JCheckBox active=new JCheckBox("Active",v==null||v.active());
        JPanel form=new JPanel(new GridLayout(0,2,12,12));
        Component[] f={new JLabel("Code"),code,new JLabel("Name"),name,new JLabel("Size"),size,new JLabel("Color"),color,new JLabel("Price (EGP)"),price,new JLabel(v==null?"Opening quantity":"Stock (use Adjust stock)"),qty,new JLabel("Barcode value"),barcode,new JLabel("Availability"),active};for(Component c:f)form.add(c);
        while(JOptionPane.showConfirmDialog(this,form,v==null?"Add product":"Edit product",JOptionPane.OK_CANCEL_OPTION,JOptionPane.PLAIN_MESSAGE)==JOptionPane.OK_OPTION) {
            try{service.saveProduct(v==null?0:v.id(),code.getText(),name.getText(),size.getText(),color.getText(),StoreService.money(price.getText()),v==null?Integer.parseInt(qty.getText().trim()):0,barcode.getText(),active.isSelected());showPage("Products");return;}catch(Exception e){error(e);}
        }
    }
    private void adjustDialog(){attempt(()->{Product v=selectedProduct();JTextField delta=new JTextField(),reason=new JTextField();JPanel f=new JPanel(new GridLayout(0,2,12,12));f.add(new JLabel("Signed quantity (+receive / -remove)"));f.add(delta);f.add(new JLabel("Reason"));f.add(reason);if(JOptionPane.showConfirmDialog(this,f,"Adjust "+v.code(),JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION){service.adjustStock(v.id(),Integer.parseInt(delta.getText().trim()),reason.getText());showPage("Products");}});}
    private JPanel posPage()throws Exception {
        JPanel p=panel();p.add(title("Point of Sale"),BorderLayout.NORTH);JPanel middle=new JPanel(new BorderLayout(12,12));middle.setOpaque(false);
        List<Product> available=service.products("",false);JComboBox<Product> choice=new JComboBox<>(available.toArray(Product[]::new));choice.setPreferredSize(new Dimension(460,36));choice.setRenderer(new DefaultListCellRenderer(){public Component getListCellRendererComponent(JList<?> l,Object o,int i,boolean s,boolean f){super.getListCellRendererComponent(l,o,i,s,f);if(o instanceof Product v)setText(v.code()+" | "+v.name()+" | "+v.size()+" / "+v.color()+" | "+StoreService.egp(v.priceCents())+" EGP | stock "+v.quantity());return this;}});
        JSpinner qty=new JSpinner(new SpinnerNumberModel(1,1,1000000,1));JTextField scan=new JTextField(18);scan.setName("pos.scan");scan.setToolTipText("Scan barcode or type exact code, then press Enter");
        Runnable add=()->attempt(()->{Product v=(Product)choice.getSelectedItem();if(v==null)throw new IllegalArgumentException("No active product.");addCart(v,(Integer)qty.getValue());});
        scan.addActionListener(e->attempt(()->{String s=scan.getText().trim();Product v=available.stream().filter(x->x.barcode().equals(s)||x.code().equals(s)).findFirst().orElseThrow(()->new IllegalArgumentException("Barcode/code not found."));addCart(v,(Integer)qty.getValue());scan.setText("");}));
        JPanel controls=new JPanel(new GridLayout(2,1,0,8));controls.setOpaque(false);controls.add(row(choice,qty,button("Add to cart",add)));controls.add(row(new JLabel("Barcode / code"),scan,new JLabel("Enter to add")));middle.add(controls,BorderLayout.NORTH);
        cartTable=table("Product ID","Product","Quantity","Unit EGP","Line EGP");cartTable.setName("pos.cart");middle.add(new JScrollPane(cartTable));middle.add(row(button("Remove line",()->{int i=cartTable.getSelectedRow();if(i<0)throw new IllegalArgumentException("Select a cart line.");cart.remove(cartTable.convertRowIndexToModel(i));attempt(this::refreshCart);}),button("Clear cart",()->{cart.clear();attempt(this::refreshCart);})),BorderLayout.SOUTH);p.add(middle);
        cartTotal=title("0.00 EGP");payment=new JComboBox<>(new String[]{"CASH","CARD","INSTAPAY","WALLET"});p.add(row(new JLabel("Full payment"),payment,cartTotal,button("Complete sale",()->attempt(()->{
            if(cart.isEmpty())throw new IllegalArgumentException("Cart is empty.");
            if(JOptionPane.showConfirmDialog(this,"Confirm full payment and complete sale?","Checkout",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
            long id=service.sell(List.copyOf(cart),(String)payment.getSelectedItem());cart.clear();showPage("Point of Sale");showReceipt(id);
        }))),BorderLayout.SOUTH);refreshCart();return p;
    }
    private void addCart(Product v,int qty)throws Exception {
        int existing=cart.stream().filter(l->l.productId()==v.id()).mapToInt(CartLine::quantity).sum();
        if((long)existing+qty>v.quantity())throw new IllegalArgumentException("Insufficient available stock.");
        cart.removeIf(l->l.productId()==v.id());cart.add(new CartLine(v.id(),existing+qty));refreshCart();
    }
    private void refreshCart()throws Exception {
        List<Product> current=service.products("",true);List<Object[]> a=new ArrayList<>();long total=0;
        for(CartLine l:cart){Product v=current.stream().filter(x->x.id()==l.productId()).findFirst().orElseThrow();long subtotal=v.priceCents()*l.quantity();total+=subtotal;a.add(new Object[]{v.id(),v.name()+" / "+v.size()+" / "+v.color(),l.quantity(),StoreService.egp(v.priceCents()),StoreService.egp(subtotal)});}rows(cartTable,a);cartTotal.setText(StoreService.egp(total)+" EGP");
    }
    private JPanel invoicesPage()throws Exception {
        JPanel p=panel();dateField=new JTextField(LocalDate.now().toString(),11);invoiceId=new JTextField(8);JPanel top=new JPanel(new BorderLayout(10,14));top.setOpaque(false);top.add(title("Invoices & Returns"),BorderLayout.NORTH);top.add(row(new JLabel("Date YYYY-MM-DD"),dateField,button("Load date",()->attempt(this::loadSales)),new JLabel("Invoice ID"),invoiceId,button("Open invoice",()->attempt(()->invoiceDialog(Long.parseLong(invoiceId.getText().trim()))))));p.add(top,BorderLayout.NORTH);
        invoiceTable=table("Invoice ID","Date & time","Cashier","Payment","Gross EGP");p.add(new JScrollPane(invoiceTable));p.add(row(button("View selected / Return",()->attempt(()->invoiceDialog(selected(invoiceTable,0)))),button("Receipt",()->attempt(()->showReceipt(selected(invoiceTable,0))))),BorderLayout.SOUTH);loadSales();return p;
    }
    private void loadSales()throws Exception{rows(invoiceTable,service.sales(dateField.getText().trim()));}
    private void invoiceDialog(long id)throws Exception {
        List<Object[]> items=service.invoiceItems(id);if(items.isEmpty())throw new IllegalArgumentException("Invoice not found.");
        JTable t=table("Item ID","Product at sale","Sold","Unit EGP","Returned","Returnable");rows(t,items);JDialog d=new JDialog(this,"Invoice #"+id,true);d.setLayout(new BorderLayout(12,12));d.add(new JScrollPane(t));
        JSpinner qty=new JSpinner(new SpinnerNumberModel(1,1,1000000,1));JTextField reason=new JTextField(22);reason.setName("return.reason");
        d.add(row(new JLabel("Return qty"),qty,new JLabel("Reason"),reason,button("Confirm return",()->attempt(()->{
            long item=selected(t,0);if(JOptionPane.showConfirmDialog(d,"Refund selected quantity and restore stock?","Confirm return",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;
            long refund=service.returnItem(item,(Integer)qty.getValue(),reason.getText());rows(t,service.invoiceItems(id));JOptionPane.showMessageDialog(d,"Return saved. Refund: "+StoreService.egp(refund)+" EGP.\nIssue the refund using the original payment method.");
        }))),BorderLayout.SOUTH);d.setSize(930,420);d.setLocationRelativeTo(this);d.setVisible(true);
    }
    private String receipt(long id)throws Exception {
        List<Object[]> items=service.invoiceItems(id);if(items.isEmpty())throw new IllegalArgumentException("Invoice not found.");
        StringBuilder s=new StringBuilder("ANTALYA\nClothing Store Management System\nInvoice #"+id+"\nCurrency: EGP\n\n");long gross=0;
        for(Object[] a:items){long price=StoreService.money(a[3].toString());int qty=((Number)a[2]).intValue();gross+=price*qty;s.append(a[1]).append("\n  ").append(qty).append(" x ").append(a[3]).append(" = ").append(StoreService.egp(price*qty)).append(" EGP").append("  [returned: ").append(a[4]).append("]\n");}
        return s.append("\nGROSS TOTAL: ").append(StoreService.egp(gross)).append(" EGP\nFull payment only. Returns recorded separately.\nUniversity demo - no real customer data.\n").toString();
    }
    private void showReceipt(long id)throws Exception {
        JTextArea area=new JTextArea(receipt(id));area.setEditable(false);area.setFont(new Font(Font.MONOSPACED,Font.PLAIN,14));JDialog d=new JDialog(this,"Receipt #"+id,true);d.add(new JScrollPane(area));d.add(row(button("Save TXT",()->attempt(()->saveText("Invoice_"+id+".txt",area.getText()))),button("Print",()->attempt(()->area.print()))),BorderLayout.SOUTH);d.setSize(650,480);d.setLocationRelativeTo(this);d.setVisible(true);
    }
    private JPanel ledgerPage()throws Exception {JPanel p=panel();p.add(title("Stock movement ledger"),BorderLayout.NORTH);JTable t=table("ID","Product code","Delta","Type","Note","User","Date & time");rows(t,service.movements());p.add(new JScrollPane(t));p.add(row(new JLabel("Latest 500 movements. Every stock change has a signed quantity and responsible user."),button("Refresh",()->showPage("Stock Ledger"))),BorderLayout.SOUTH);return p;}
    private JPanel reportsPage() {
        JPanel p=panel();p.add(title("Daily sales report"),BorderLayout.NORTH);JTextField date=new JTextField(LocalDate.now().toString(),12);JTextArea summary=new JTextArea();summary.setEditable(false);summary.setFont(new Font(Font.MONOSPACED,Font.PLAIN,18));summary.setMargin(new Insets(25,25,25,25));
        Runnable load=()->attempt(()->{DailyReport d=service.report(date.getText().trim());summary.setText("BUSINESS DATE     "+d.day()+"\n\nINVOICE COUNT     "+d.invoices()+"\nGROSS SALES       "+StoreService.egp(d.grossCents())+" EGP\nREFUNDS           "+StoreService.egp(d.refundsCents())+" EGP\nNET SALES         "+StoreService.egp(d.netCents())+" EGP\n\nUNITS SOLD        "+d.unitsSold()+"\nUNITS RETURNED    "+d.unitsReturned()+"\n\nRefunds belong to the day of return.\nNet sales = gross sales - refunds.\nThis is revenue, not profit. No cost/tax model.");});
        JPanel body=new JPanel(new BorderLayout(12,12));body.setOpaque(false);body.add(row(new JLabel("Date YYYY-MM-DD"),date,button("Generate",load)),BorderLayout.NORTH);body.add(new JScrollPane(summary));p.add(body);p.add(row(button("Export TXT",()->attempt(()->saveText("ANTALYA_Daily_Report.txt",summary.getText())))),BorderLayout.SOUTH);load.run();return p;
    }
    private JPanel usersPage()throws Exception {
        JPanel p=panel();p.add(title("User accounts"),BorderLayout.NORTH);JTable t=table("ID","Username","Role","Active");rows(t,service.users());p.add(new JScrollPane(t));
        p.add(row(button("Create user",()->{JTextField name=new JTextField();JPasswordField pass=new JPasswordField();JComboBox<Role> role=new JComboBox<>(Role.values());JPanel f=new JPanel(new GridLayout(0,2,12,12));f.add(new JLabel("Username"));f.add(name);f.add(new JLabel("Password (8+ characters)"));f.add(pass);f.add(new JLabel("Role"));f.add(role);if(JOptionPane.showConfirmDialog(this,f,"Create user",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)attempt(()->{service.addUser(name.getText(),pass.getPassword(),(Role)role.getSelectedItem());showPage("User Accounts");});}),new JLabel("Admin manages accounts. Every user can change their own password.")),BorderLayout.SOUTH);return p;
    }
    private void passwordDialog(){JPasswordField old=new JPasswordField(),fresh=new JPasswordField();JPanel p=new JPanel(new GridLayout(0,2,12,12));p.add(new JLabel("Current password"));p.add(old);p.add(new JLabel("New password (8+ characters)"));p.add(fresh);if(JOptionPane.showConfirmDialog(this,p,"Change password",JOptionPane.OK_CANCEL_OPTION)==JOptionPane.OK_OPTION)attempt(()->{service.changePassword(old.getPassword(),fresh.getPassword());JOptionPane.showMessageDialog(this,"Password changed.");});}
    private JPanel teamPage()throws Exception {
        JPanel p=panel();p.add(title("Team Members"),BorderLayout.NORTH);JTextArea info=new JTextArea();info.setFont(new Font(Font.SANS_SERIF,Font.PLAIN,17));info.setMargin(new Insets(22,22,22,22));info.setLineWrap(true);info.setWrapStyleWord(true);
        Path file=App.home().resolve("team-members.txt");info.setText(Files.exists(file)?Files.readString(file):"Team member names and academic IDs pending.");boolean edit=service.currentUser().role()==Role.ADMIN;info.setEditable(edit);p.add(new JScrollPane(info));p.add(row(new JLabel("Java Programming | Dr. Mohammed AbdelFattah"),button(edit?"Save team members":"Refresh",()->attempt(()->{if(edit)Files.writeString(file,info.getText(),StandardCharsets.UTF_8);else info.setText(Files.readString(file));JOptionPane.showMessageDialog(this,"Team page updated. PDF is separate; see README.");}))),BorderLayout.SOUTH);return p;
    }
    private void saveText(String name,String content)throws Exception {JFileChooser f=new JFileChooser();f.setSelectedFile(new java.io.File(name));if(f.showSaveDialog(this)==JFileChooser.APPROVE_OPTION){Path out=f.getSelectedFile().toPath();if(Files.exists(out)&&JOptionPane.showConfirmDialog(this,"Replace existing file?","Export",JOptionPane.YES_NO_OPTION)!=JOptionPane.YES_OPTION)return;Files.writeString(out,content,StandardCharsets.UTF_8);}}
}
