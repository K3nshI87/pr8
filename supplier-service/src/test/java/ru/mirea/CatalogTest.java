package ru.mirea;
import java.util.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;
import ru.mirea.contracts.Models.Product;
class CatalogTest {
 @SuppressWarnings("unchecked") @Test void checksQuantityBeforeReturningProduct(){var db=mock(JdbcTemplate.class);var product=new Product(1,"Farm","Soup",new BigDecimal("85"),2,"test");when(db.query(anyString(),any(org.springframework.jdbc.core.RowMapper.class),eq(1L))).thenReturn(List.of(product));var catalog=new Catalog(db,"test");assertEquals(product,catalog.check(1,2));assertThrows(org.springframework.web.server.ResponseStatusException.class,()->catalog.check(1,3));}
 @SuppressWarnings("unchecked") @Test void returnsNotFoundForMissingProduct(){var db=mock(JdbcTemplate.class);when(db.query(anyString(),any(org.springframework.jdbc.core.RowMapper.class),eq(99L))).thenReturn(List.of());assertThrows(org.springframework.web.server.ResponseStatusException.class,()->new Catalog(db,"test").check(99,1));}
}
