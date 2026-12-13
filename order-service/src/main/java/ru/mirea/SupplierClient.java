package ru.mirea;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
import ru.mirea.contracts.Models.Product;
@FeignClient(name="supplier-service") public interface SupplierClient {
 @GetMapping("/api/suppliers/products/{id}") Product check(@PathVariable("id")long id,@RequestParam("quantity")int quantity);
}
