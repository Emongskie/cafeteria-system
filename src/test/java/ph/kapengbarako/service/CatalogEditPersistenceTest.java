package ph.kapengbarako.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import ph.kapengbarako.dto.ApiDtos.ProductInput;
import ph.kapengbarako.dto.ApiDtos.SupplyInput;
import ph.kapengbarako.entity.OrderItem;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.entity.SupplyItem;
import ph.kapengbarako.repository.ActivityLogRepository;
import ph.kapengbarako.repository.OrderRepository;
import ph.kapengbarako.repository.ProductRepository;
import ph.kapengbarako.repository.SupplyRepository;

@DataJpaTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:catalog-edit;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class CatalogEditPersistenceTest {
    @Autowired TestEntityManager entityManager;
    @Autowired ProductRepository products;
    @Autowired SupplyRepository supplies;
    @Autowired OrderRepository orders;
    @Autowired ActivityLogRepository activities;

    private ProductService productService;
    private SupplyService supplyService;

    @BeforeEach void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-07T00:00:00Z"), ZoneId.of("Asia/Manila"));
        productService = new ProductService(products, activities, clock);
        supplyService = new SupplyService(supplies, activities, clock);
    }

    @Test void addsThenEditsOneProductRecordWithoutCreatingADuplicate() {
        var added = productService.create(new ProductInput("Test Barako", "Coffee", "Freshly added",
            new BigDecimal("88.00"), null, true, null, List.of("Small", "Medium", "Large"),
            Map.of("Small", new BigDecimal("78.00"), "Medium", new BigDecimal("88.00"), "Large", new BigDecimal("98.00")), 5));
        entityManager.flush();
        Long originalId = added.id();

        var updated = productService.update(originalId, new ProductInput("Test Barako Updated", "Coffee", "Edited",
            new BigDecimal("92.00"), null, true, null, List.of("Small", "Medium", "Large"),
            Map.of("Small", new BigDecimal("82.00"), "Medium", new BigDecimal("92.00"), "Large", new BigDecimal("102.00")), 5));
        entityManager.flush();
        entityManager.clear();

        assertEquals(originalId, updated.id());
        assertEquals(1, products.count());
        assertEquals("Test Barako Updated", products.findById(originalId).orElseThrow().getName());
    }

    @Test void editsPersistOnTheSameProductAndKeepItsStockAndOrderHistory() {
        Product saved = products.saveAndFlush(new Product("Original Barako", "Coffee", "Original description",
            new BigDecimal("80.00"), "/api/media/coffee-1", true, 12));
        saved.setReorderLevel(4);
        products.flush();
        Long originalId = saved.getId();

        ShopOrder order = new ShopOrder("KB-EDIT-PRODUCT", "Test Customer", "COMPLETED", "GCASH", "PAID",
            new BigDecimal("80.00"), null, null, Instant.parse("2026-12-06T12:00:00Z"));
        order.addItem(new OrderItem(originalId, "Original Barako", "Regular", new BigDecimal("80.00"), 1,
            new BigDecimal("80.00")));
        orders.saveAndFlush(order);

        productService.update(originalId, new ProductInput("Updated Barako", "Coffee", "Updated description",
            new BigDecimal("90.00"), "/api/media/coffee-1", true, 12, List.of("Small", "Medium", "Large"),
            Map.of("Small", new BigDecimal("80.00"), "Medium", new BigDecimal("85.00"), "Large", new BigDecimal("90.00")), 4));
        entityManager.flush();
        entityManager.clear();

        Product reloaded = products.findById(originalId).orElseThrow();
        assertEquals(originalId, reloaded.getId());
        assertEquals(1, products.count());
        assertEquals("Updated Barako", reloaded.getName());
        assertEquals("Updated description", reloaded.getDescription());
        assertEquals(new BigDecimal("90.00"), reloaded.getPrice());
        assertEquals(12, reloaded.getStockQuantity());
        assertEquals(4, reloaded.getReorderLevel());
        assertEquals("/api/media/coffee-1", reloaded.getImageUrl());

        ShopOrder savedOrder = orders.findByOrderNumber("KB-EDIT-PRODUCT").orElseThrow();
        assertEquals(1, savedOrder.getItems().size());
        assertEquals(originalId, savedOrder.getItems().get(0).getProductId());
        assertEquals("Original Barako", savedOrder.getItems().get(0).getProductName());
        assertEquals(new BigDecimal("80.00"), savedOrder.getItems().get(0).getUnitPrice());
    }

    @Test void editsPersistOnTheSameSupplyAndKeepItsInventoryValues() {
        SupplyItem saved = supplies.saveAndFlush(new SupplyItem("Coffee beans", "kg", 8, 3));
        Long originalId = saved.getId();

        supplyService.update(originalId, new SupplyInput("Barako beans", "kg", 8, 3));
        entityManager.flush();
        entityManager.clear();

        SupplyItem reloaded = supplies.findById(originalId).orElseThrow();
        assertNotNull(reloaded.getUpdatedAt());
        assertEquals(originalId, reloaded.getId());
        assertEquals(1, supplies.count());
        assertEquals("Barako beans", reloaded.getName());
        assertEquals("kg", reloaded.getUnit());
        assertEquals(8, reloaded.getQuantity());
        assertEquals(3, reloaded.getReorderAt());
    }
}
