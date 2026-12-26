package com.inventrix;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.sql.Statement;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
@CrossOrigin
public class ApiController {
 private final JdbcTemplate db;
 public ApiController(JdbcTemplate db) { this.db = db; }

 private Map<String,Object> one(String sql, Object... args) {
  List<Map<String,Object>> rows = db.queryForList(sql,args);
  return rows.isEmpty()?null:rows.get(0);
 }
 private List<Map<String,Object>> all(String sql,Object...args){ return db.queryForList(sql,args); }
 private long insertId(String sql,Object...args){
  KeyHolder keys=new GeneratedKeyHolder();
  db.update(con->{var ps=con.prepareStatement(sql,Statement.RETURN_GENERATED_KEYS); for(int i=0;i<args.length;i++) ps.setObject(i+1,args[i]); return ps;},keys);
  Number key=keys.getKey(); if(key==null) throw new IllegalStateException("Database did not return a generated ID"); return key.longValue();
 }
 private String str(Map<String,Object> m,String k,String d){ Object v=m.get(k); return v==null?d:String.valueOf(v).trim(); }
 private long lng(Map<String,Object> m,String k,long d){ Object v=m.get(k); return v==null||String.valueOf(v).isBlank()?d:Long.parseLong(String.valueOf(v)); }
 private int integer(Map<String,Object> m,String k,int d){ Object v=m.get(k); return v==null||String.valueOf(v).isBlank()?d:Integer.parseInt(String.valueOf(v)); }
 private BigDecimal money(Map<String,Object> m,String k){ Object v=m.get(k); return v==null||String.valueOf(v).isBlank()?BigDecimal.ZERO:new BigDecimal(String.valueOf(v)); }
 private void required(String value,String field){ if(value==null||value.isBlank()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,field+" is required"); }
 private String ref(String prefix){ return prefix+"-"+System.currentTimeMillis()+"-"+(int)(Math.random()*900+100); }

 @GetMapping("/health") public Map<String,Object> health(){ return Map.of("status","UP","application","INVENTRIX"); }

 @GetMapping("/dashboard")
 public Map<String,Object> dashboard(){
  Map<String,Object> d=new LinkedHashMap<>();
  d.put("products",one("SELECT COUNT(*) total FROM products WHERE active=1").get("total"));
  d.put("stockUnits",one("SELECT COALESCE(SUM(quantity),0) total FROM products WHERE active=1").get("total"));
  d.put("stockValue",one("SELECT COALESCE(SUM(quantity*cost_price),0) total FROM products WHERE active=1").get("total"));
  d.put("lowStock",one("SELECT COUNT(*) total FROM products WHERE active=1 AND quantity<=reorder_level").get("total"));
  d.put("salesToday",one("SELECT COALESCE(SUM(subtotal),0) total FROM sales WHERE sale_date=CURDATE() AND status='COMPLETED'").get("total"));
  d.put("purchasesToday",one("SELECT COALESCE(SUM(subtotal),0) total FROM purchase_orders WHERE order_date=CURDATE() AND status='RECEIVED'").get("total"));
  d.put("recentMovements",all("SELECT m.id,m.movement_type,m.quantity_change,m.balance_after,m.created_at,p.name product_name,p.sku FROM stock_movements m JOIN products p ON p.id=m.product_id ORDER BY m.id DESC LIMIT 8"));
  d.put("lowStockItems",all("SELECT id,sku,name,quantity,reorder_level,unit FROM products WHERE active=1 AND quantity<=reorder_level ORDER BY quantity ASC LIMIT 8"));
  return d;
 }

 @GetMapping("/products")
 public List<Map<String,Object>> products(@RequestParam(required=false) String q){
  String term="%"+(q==null?"":q.trim())+"%";
  return all("SELECT p.*,c.name category_name,s.name supplier_name FROM products p LEFT JOIN categories c ON c.id=p.category_id LEFT JOIN suppliers s ON s.id=p.supplier_id WHERE p.active=1 AND (p.name LIKE ? OR p.sku LIKE ?) ORDER BY p.id DESC",term,term);
 }
 @PostMapping("/products")
 public Map<String,Object> createProduct(@RequestBody Map<String,Object> m){
  required(str(m,"sku",""),"SKU"); required(str(m,"name",""),"Product name");
  long productId=insertId("INSERT INTO products(sku,name,category_id,supplier_id,description,unit,cost_price,selling_price,quantity,reorder_level) VALUES(?,?,?,?,?,?,?,?,?,?)",
   str(m,"sku",""),str(m,"name",""),nullableId(m,"categoryId"),nullableId(m,"supplierId"),str(m,"description",""),str(m,"unit","pcs"),money(m,"costPrice"),money(m,"sellingPrice"),integer(m,"quantity",0),integer(m,"reorderLevel",5));
  Map<String,Object> p=one("SELECT * FROM products WHERE id=?",productId);
  if(integer(m,"quantity",0)!=0) movement(((Number)p.get("id")).longValue(),"OPENING_STOCK",integer(m,"quantity",0),integer(m,"quantity",0),"PRODUCT",((Number)p.get("id")).longValue(),"Opening stock");
  return p;
 }
 @PutMapping("/products/{id}")
 public Map<String,Object> updateProduct(@PathVariable long id,@RequestBody Map<String,Object> m){
  Map<String,Object> old=one("SELECT * FROM products WHERE id=? AND active=1",id); if(old==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Product not found");
  db.update("UPDATE products SET sku=?,name=?,category_id=?,supplier_id=?,description=?,unit=?,cost_price=?,selling_price=?,reorder_level=? WHERE id=?",
   str(m,"sku",String.valueOf(old.get("sku"))),str(m,"name",String.valueOf(old.get("name"))),nullableId(m,"categoryId"),nullableId(m,"supplierId"),str(m,"description",""),str(m,"unit","pcs"),money(m,"costPrice"),money(m,"sellingPrice"),integer(m,"reorderLevel",5),id);
  return one("SELECT * FROM products WHERE id=?",id);
 }
 @DeleteMapping("/products/{id}") public Map<String,Object> deleteProduct(@PathVariable long id){
  int n=db.update("UPDATE products SET active=0 WHERE id=?",id); if(n==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Product not found");
  return Map.of("message","Product archived");
 }
 private Long nullableId(Map<String,Object> m,String k){ Object v=m.get(k); return v==null||String.valueOf(v).isBlank()?null:Long.valueOf(String.valueOf(v)); }

 @GetMapping("/categories") public List<Map<String,Object>> categories(){ return all("SELECT c.*,COUNT(p.id) product_count FROM categories c LEFT JOIN products p ON p.category_id=c.id AND p.active=1 GROUP BY c.id ORDER BY c.name"); }
 @PostMapping("/categories") public Map<String,Object> addCategory(@RequestBody Map<String,Object> m){ required(str(m,"name",""),"Category name"); long id=insertId("INSERT INTO categories(name,description) VALUES(?,?)",str(m,"name",""),str(m,"description","")); return one("SELECT * FROM categories WHERE id=?",id); }
 @PutMapping("/categories/{id}") public Map<String,Object> editCategory(@PathVariable long id,@RequestBody Map<String,Object> m){ db.update("UPDATE categories SET name=?,description=? WHERE id=?",str(m,"name",""),str(m,"description",""),id); return one("SELECT * FROM categories WHERE id=?",id); }
 @DeleteMapping("/categories/{id}") public Map<String,Object> removeCategory(@PathVariable long id){ db.update("DELETE FROM categories WHERE id=?",id); return Map.of("message","Category deleted"); }

 @GetMapping("/suppliers") public List<Map<String,Object>> suppliers(){ return all("SELECT * FROM suppliers ORDER BY id DESC"); }
 @PostMapping("/suppliers") public Map<String,Object> addSupplier(@RequestBody Map<String,Object> m){ required(str(m,"name",""),"Supplier name"); long id=insertId("INSERT INTO suppliers(name,contact_person,email,phone,address) VALUES(?,?,?,?,?)",str(m,"name",""),str(m,"contactPerson",""),str(m,"email",""),str(m,"phone",""),str(m,"address","")); return one("SELECT * FROM suppliers WHERE id=?",id); }
 @PutMapping("/suppliers/{id}") public Map<String,Object> editSupplier(@PathVariable long id,@RequestBody Map<String,Object> m){ db.update("UPDATE suppliers SET name=?,contact_person=?,email=?,phone=?,address=? WHERE id=?",str(m,"name",""),str(m,"contactPerson",""),str(m,"email",""),str(m,"phone",""),str(m,"address",""),id); return one("SELECT * FROM suppliers WHERE id=?",id); }
 @DeleteMapping("/suppliers/{id}") public Map<String,Object> removeSupplier(@PathVariable long id){ db.update("DELETE FROM suppliers WHERE id=?",id); return Map.of("message","Supplier deleted"); }

 @GetMapping("/customers") public List<Map<String,Object>> customers(){ return all("SELECT * FROM customers ORDER BY id DESC"); }
 @PostMapping("/customers") public Map<String,Object> addCustomer(@RequestBody Map<String,Object> m){ required(str(m,"name",""),"Customer name"); long id=insertId("INSERT INTO customers(name,email,phone,address) VALUES(?,?,?,?)",str(m,"name",""),str(m,"email",""),str(m,"phone",""),str(m,"address","")); return one("SELECT * FROM customers WHERE id=?",id); }
 @PutMapping("/customers/{id}") public Map<String,Object> editCustomer(@PathVariable long id,@RequestBody Map<String,Object> m){ db.update("UPDATE customers SET name=?,email=?,phone=?,address=? WHERE id=?",str(m,"name",""),str(m,"email",""),str(m,"phone",""),str(m,"address",""),id); return one("SELECT * FROM customers WHERE id=?",id); }
 @DeleteMapping("/customers/{id}") public Map<String,Object> removeCustomer(@PathVariable long id){ db.update("DELETE FROM customers WHERE id=?",id); return Map.of("message","Customer deleted"); }

 private void movement(long productId,String type,int change,int balance,String refType,Long refId,String notes){
  db.update("INSERT INTO stock_movements(product_id,movement_type,quantity_change,balance_after,reference_type,reference_id,notes) VALUES(?,?,?,?,?,?,?)",productId,type,change,balance,refType,refId,notes);
 }
 @GetMapping("/movements") public List<Map<String,Object>> movements(){ return all("SELECT m.*,p.name product_name,p.sku FROM stock_movements m JOIN products p ON p.id=m.product_id ORDER BY m.id DESC LIMIT 250"); }
 @PostMapping("/adjustments") @Transactional
 public Map<String,Object> adjust(@RequestBody Map<String,Object> m){
  long pid=lng(m,"productId",0); int target=integer(m,"newQuantity",-1); required(str(m,"reason",""),"Reason");
  Map<String,Object> p=one("SELECT * FROM products WHERE id=? AND active=1 FOR UPDATE",pid); if(p==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Product not found");
  int previous=((Number)p.get("quantity")).intValue(); if(target<0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Quantity cannot be negative");
  int diff=target-previous; db.update("UPDATE products SET quantity=? WHERE id=?",target,pid);
  db.update("INSERT INTO stock_adjustments(product_id,previous_quantity,new_quantity,difference,reason) VALUES(?,?,?,?,?)",pid,previous,target,diff,str(m,"reason",""));
  movement(pid,"ADJUSTMENT",diff,target,"ADJUSTMENT",null,str(m,"reason",""));
  return Map.of("productId",pid,"previousQuantity",previous,"newQuantity",target,"difference",diff);
 }

 @GetMapping("/purchases") public List<Map<String,Object>> purchases(){ return all("SELECT po.*,s.name supplier_name FROM purchase_orders po LEFT JOIN suppliers s ON s.id=po.supplier_id ORDER BY po.id DESC"); }
 @PostMapping("/purchases") @Transactional
 public Map<String,Object> purchase(@RequestBody Map<String,Object> m){
  List<Map<String,Object>> items=(List<Map<String,Object>>)m.get("items"); if(items==null||items.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Add at least one item");
  String reference=ref("PUR"); BigDecimal total=BigDecimal.ZERO;
  for(Map<String,Object> it:items){ int q=integer(it,"quantity",0); if(q<=0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Quantity must be positive"); total=total.add(money(it,"unitCost").multiply(BigDecimal.valueOf(q))); }
  long purchaseId=insertId("INSERT INTO purchase_orders(reference_no,supplier_id,order_date,subtotal,notes) VALUES(?,?,?,?,?)",reference,nullableId(m,"supplierId"),LocalDate.now(),total,str(m,"notes",""));
  for(Map<String,Object> it:items){
   long pid=lng(it,"productId",0); int q=integer(it,"quantity",0); BigDecimal cost=money(it,"unitCost");
   Map<String,Object> p=one("SELECT * FROM products WHERE id=? AND active=1 FOR UPDATE",pid); if(p==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid product: "+pid);
   int balance=((Number)p.get("quantity")).intValue()+q; BigDecimal line=cost.multiply(BigDecimal.valueOf(q));
   db.update("INSERT INTO purchase_items(purchase_id,product_id,quantity,unit_cost,line_total) VALUES(?,?,?,?,?)",purchaseId,pid,q,cost,line);
   db.update("UPDATE products SET quantity=?,cost_price=? WHERE id=?",balance,cost,pid);
   movement(pid,"PURCHASE_IN",q,balance,"PURCHASE",purchaseId,"Purchase "+reference);
  }
  return one("SELECT * FROM purchase_orders WHERE id=?",purchaseId);
 }

 @GetMapping("/sales") public List<Map<String,Object>> sales(){ return all("SELECT s.*,c.name customer_name FROM sales s LEFT JOIN customers c ON c.id=s.customer_id ORDER BY s.id DESC"); }
 @PostMapping("/sales") @Transactional
 public Map<String,Object> sale(@RequestBody Map<String,Object> m){
  List<Map<String,Object>> items=(List<Map<String,Object>>)m.get("items"); if(items==null||items.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Add at least one item");
  String reference=ref("SAL"); BigDecimal total=BigDecimal.ZERO;
  for(Map<String,Object> it:items){ int q=integer(it,"quantity",0); if(q<=0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Quantity must be positive"); total=total.add(money(it,"unitPrice").multiply(BigDecimal.valueOf(q))); }
  long saleId=insertId("INSERT INTO sales(reference_no,customer_id,sale_date,subtotal,notes) VALUES(?,?,?,?,?)",reference,nullableId(m,"customerId"),LocalDate.now(),total,str(m,"notes",""));
  for(Map<String,Object> it:items){
   long pid=lng(it,"productId",0); int q=integer(it,"quantity",0); BigDecimal price=money(it,"unitPrice");
   Map<String,Object> p=one("SELECT * FROM products WHERE id=? AND active=1 FOR UPDATE",pid); if(p==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid product: "+pid);
   int current=((Number)p.get("quantity")).intValue(); if(current<q) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Insufficient stock for "+p.get("name")+" (available "+current+")");
   int balance=current-q; BigDecimal line=price.multiply(BigDecimal.valueOf(q));
   db.update("INSERT INTO sale_items(sale_id,product_id,quantity,unit_price,line_total) VALUES(?,?,?,?,?)",saleId,pid,q,price,line);
   db.update("UPDATE products SET quantity=? WHERE id=?",balance,pid);
   movement(pid,"SALE_OUT",-q,balance,"SALE",saleId,"Sale "+reference);
  }
  return one("SELECT * FROM sales WHERE id=?",saleId);
 }

 @GetMapping("/reports/stock") public List<Map<String,Object>> stockReport(){ return all("SELECT p.sku,p.name,c.name category,p.quantity,p.unit,p.cost_price,p.selling_price,(p.quantity*p.cost_price) stock_value,p.reorder_level,CASE WHEN p.quantity<=p.reorder_level THEN 'LOW' ELSE 'OK' END stock_status FROM products p LEFT JOIN categories c ON c.id=p.category_id WHERE p.active=1 ORDER BY p.name"); }
 @GetMapping("/reports/sales") public List<Map<String,Object>> salesReport(){ return all("SELECT DATE_FORMAT(sale_date,'%Y-%m') month,COUNT(*) transactions,COALESCE(SUM(subtotal),0) revenue FROM sales WHERE status='COMPLETED' GROUP BY DATE_FORMAT(sale_date,'%Y-%m') ORDER BY month DESC LIMIT 12"); }
 @GetMapping("/transactions/{type}/{id}/items")
 public List<Map<String,Object>> transactionItems(@PathVariable String type,@PathVariable long id){
  if(type.equals("sales")) return all("SELECT si.*,p.name product_name,p.sku FROM sale_items si JOIN products p ON p.id=si.product_id WHERE si.sale_id=?",id);
  if(type.equals("purchases")) return all("SELECT pi.*,p.name product_name,p.sku FROM purchase_items pi JOIN products p ON p.id=pi.product_id WHERE pi.purchase_id=?",id);
  throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown transaction type");
 }

 @PostMapping("/returns") @Transactional
 public Map<String,Object> returnItem(@RequestBody Map<String,Object> m){
  String type=str(m,"returnType",""); if(!type.equals("SALES")&&!type.equals("PURCHASE")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Return type must be SALES or PURCHASE");
  long pid=lng(m,"productId",0); int q=integer(m,"quantity",0); if(q<=0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Quantity must be positive");
  Map<String,Object> p=one("SELECT * FROM products WHERE id=? FOR UPDATE",pid); if(p==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Product not found");
  String reference=ref("RET"); int old=((Number)p.get("quantity")).intValue(); int change=type.equals("SALES")?q:-q; int balance=old+change;
  if(balance<0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Insufficient stock for purchase return");
  db.update("INSERT INTO returns(return_type,reference_no,original_transaction_id,product_id,quantity,reason) VALUES(?,?,?,?,?,?)",type,reference,lng(m,"transactionId",0)==0?null:lng(m,"transactionId",0),pid,q,str(m,"reason",""));
  db.update("UPDATE products SET quantity=? WHERE id=?",balance,pid);
  movement(pid,type.equals("SALES")?"SALES_RETURN_IN":"PURCHASE_RETURN_OUT",change,balance,"RETURN",null,str(m,"reason",""));
  return Map.of("referenceNo",reference,"balanceAfter",balance);
 }
}
