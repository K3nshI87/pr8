CREATE TABLE IF NOT EXISTS products(id BIGINT PRIMARY KEY,supplier VARCHAR(120) NOT NULL,name VARCHAR(120) NOT NULL,price NUMERIC(12,2) NOT NULL CHECK(price>0),available INTEGER NOT NULL CHECK(available>=0));
INSERT INTO products VALUES(1,'Fresh Foods','Soup',85.00,100),(2,'Green Farm','Coffee',420.00,50),(3,'Fresh Foods','Bread',67.00,0) ON CONFLICT DO NOTHING;
