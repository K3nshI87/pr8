package ru.mirea.contracts;
import java.math.BigDecimal;
import java.util.UUID;
public final class Models {
    private Models() {}
    public record Product(long id,String supplier,String name,BigDecimal price,int available,String instanceId) {}
    public record OrderCreated(UUID eventId,UUID orderId,String customer,String address,BigDecimal price,String requestId) {}
}
