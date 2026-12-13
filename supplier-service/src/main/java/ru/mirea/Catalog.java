package ru.mirea;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import org.slf4j.*;
import ru.mirea.contracts.Models.Product;
@RestController @RequestMapping("/api/suppliers") public class Catalog {
 private final JdbcTemplate db;private final String instance;
 public Catalog(JdbcTemplate db,@Value("${app.instance}")String instance){this.db=db;this.instance=instance;}
 private org.springframework.jdbc.core.RowMapper<Product> mapper(){return (rs,n)->new Product(rs.getLong("id"),rs.getString("supplier"),rs.getString("name"),rs.getBigDecimal("price"),rs.getInt("available"),instance);}
 @GetMapping("/products") public List<Product> products(){return db.query("SELECT * FROM products ORDER BY id",mapper());}
 @GetMapping("/products/{id}") public Product check(@PathVariable long id,@RequestParam(defaultValue="1") int quantity){
   if(quantity<1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Quantity must be positive");
   var p=db.query("SELECT * FROM products WHERE id=?",mapper(),id).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Product not found"));
   if(p.available()<quantity)throw new ResponseStatusException(HttpStatus.CONFLICT,"Insufficient available quantity");
   LoggerFactory.getLogger(Catalog.class).info("CATALOG_CHECK product={} quantity={} available={}",id,quantity,p.available());return p;
 }
}
