CREATE INDEX idx_returns_date ON returns(returned_at);

CREATE INDEX idx_returns_item ON returns(sale_item_id);

CREATE INDEX idx_sales_date ON sales(sold_at);

CREATE TABLE products(
id INTEGER PRIMARY KEY, code TEXT NOT NULL UNIQUE, name TEXT NOT NULL,
size TEXT NOT NULL, color TEXT NOT NULL, price_cents INTEGER NOT NULL CHECK(price_cents>0),
quantity INTEGER NOT NULL CHECK(quantity>=0), barcode TEXT NOT NULL UNIQUE,
active INTEGER NOT NULL DEFAULT 1 CHECK(active IN(0,1)));

CREATE TABLE returns(
id INTEGER PRIMARY KEY, sale_item_id INTEGER NOT NULL REFERENCES sale_items(id),
user_id INTEGER NOT NULL REFERENCES users(id), quantity INTEGER NOT NULL CHECK(quantity>0),
refund_cents INTEGER NOT NULL CHECK(refund_cents>0), reason TEXT NOT NULL,
returned_at TEXT NOT NULL DEFAULT(datetime('now','localtime')));

CREATE TABLE sale_items(
id INTEGER PRIMARY KEY, sale_id INTEGER NOT NULL REFERENCES sales(id),
product_id INTEGER NOT NULL REFERENCES products(id),
product_label TEXT NOT NULL, quantity INTEGER NOT NULL CHECK(quantity>0),
unit_price_cents INTEGER NOT NULL CHECK(unit_price_cents>0), UNIQUE(sale_id,product_id));

CREATE TABLE sales(
id INTEGER PRIMARY KEY, sold_at TEXT NOT NULL DEFAULT(datetime('now','localtime')),
user_id INTEGER NOT NULL REFERENCES users(id),
payment_method TEXT NOT NULL CHECK(payment_method IN('CASH','CARD','INSTAPAY','WALLET')),
total_cents INTEGER NOT NULL CHECK(total_cents>0));

CREATE TABLE stock_movements(
id INTEGER PRIMARY KEY, product_id INTEGER NOT NULL REFERENCES products(id),
user_id INTEGER NOT NULL REFERENCES users(id), delta INTEGER NOT NULL CHECK(delta<>0),
movement_type TEXT NOT NULL CHECK(movement_type IN('OPENING','ADJUSTMENT','SALE','RETURN')),
note TEXT NOT NULL, created_at TEXT NOT NULL DEFAULT(datetime('now','localtime')));

CREATE TABLE users(
id INTEGER PRIMARY KEY, username TEXT NOT NULL UNIQUE,
password_hash TEXT NOT NULL, role TEXT NOT NULL CHECK(role IN ('ADMIN','MANAGER','CASHIER')),
active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0,1)));

CREATE TRIGGER prevent_excess_return BEFORE INSERT ON returns
WHEN NEW.quantity + COALESCE((SELECT SUM(quantity) FROM returns WHERE sale_item_id=NEW.sale_item_id),0)
     > (SELECT quantity FROM sale_items WHERE id=NEW.sale_item_id)
BEGIN SELECT RAISE(ABORT,'Return exceeds sold quantity'); END;