package ph.kapengbarako.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import ph.kapengbarako.entity.OrderItem;
import ph.kapengbarako.entity.PaymentRecord;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.repository.OrderItemRepository;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.PaymentRepository;
import ph.kapengbarako.repository.ProductRepository;

@DataJpaTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:best-seller-query;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class BestSellerQueryTest {
    @Autowired TestEntityManager entityManager;
    @Autowired OrderItemRepository items;
    @Autowired OrderRepository orders;
    @Autowired PaymentRepository payments;
    @Autowired ProductRepository products;

    @Test void joinsSalesToTheCurrentProductNameAndFallsBackToTheHistoricalNameIfDeleted() {
        Instant createdAt=Instant.parse("2026-12-07T04:00:00Z");
        Product product=products.saveAndFlush(new Product("Fita", "Treats", "Crackers", new BigDecimal("25.00"), null, true, 10));
        Long productId=product.getId();
        ShopOrder order=new ShopOrder("KB-BEST-SELLER", "Test Customer", "COMPLETED", "GCASH", "PAID",
            new BigDecimal("75.00"), null, BigDecimal.ZERO, createdAt);
        order.addItem(new OrderItem(productId, "Fita", "Regular", new BigDecimal("25.00"), 3, new BigDecimal("75.00")));
        orders.saveAndFlush(order);
        PaymentRecord payment=new PaymentRecord(order,"GCASH","PENDING",new BigDecimal("75.00"),createdAt);
        payment.markOwnerVerified(createdAt);
        payments.saveAndFlush(payment);
        entityManager.flush();
        entityManager.clear();

        Product reloaded=products.findById(productId).orElseThrow();
        reloaded.update("Pinakagwapong Tao sa Balat ng Lupa", "Treats", "Crackers", new BigDecimal("25.00"), null, true, 10);
        entityManager.flush();

        var renamed=items.findBestSeller(createdAt.minusSeconds(1),createdAt.plusSeconds(1)).orElseThrow();
        assertEquals(productId,renamed.getProductId());
        assertEquals("Pinakagwapong Tao sa Balat ng Lupa",renamed.getProductName());
        assertEquals(3L,renamed.getQuantity());

        products.delete(reloaded);
        entityManager.flush();
        var deletedFallback=items.findBestSeller(createdAt.minusSeconds(1),createdAt.plusSeconds(1)).orElseThrow();
        assertEquals("Fita",deletedFallback.getProductName());
        assertEquals(3L,deletedFallback.getQuantity());
        assertEquals("Fita",order.getItems().getFirst().getProductName());
    }
}
