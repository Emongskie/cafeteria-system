package ph.kapengbarako.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.Transactional;
import ph.kapengbarako.entity.OwnerProfile;
import ph.kapengbarako.entity.Product;
import ph.kapengbarako.repository.OwnerProfileRepository;
import ph.kapengbarako.repository.ProductRepository;
import ph.kapengbarako.entity.ShopSettings;
import ph.kapengbarako.repository.ShopSettingsRepository;

@Configuration
public class SeedData {
    @Bean
    ApplicationRunner seedInitialData(ProductRepository products, OwnerProfileRepository profiles, ShopSettingsRepository settings, Clock clock) {
        return args -> {
            if (products.count() == 0) {
                List<Product> starter = List.of(
                    new Product("Kapeng Barako", "Coffee", "Bold Barako coffee, served hot.", new BigDecimal("70.00"), null, true, null),
                    new Product("Cappuccino", "Coffee", "Espresso with silky steamed milk.", new BigDecimal("85.00"), null, true, null),
                    new Product("Iced Latte", "Coffee", "Chilled espresso and fresh milk.", new BigDecimal("95.00"), null, true, null),
                    new Product("Iced Americano", "Coffee", "Double espresso over ice.", new BigDecimal("80.00"), null, true, null),
                    new Product("Matcha Cloud", "Tea", "Earthy matcha with a soft milk cap.", new BigDecimal("110.00"), null, true, null),
                    new Product("Peach Tea", "Tea", "Black tea with sweet peach.", new BigDecimal("75.00"), null, true, null),
                    new Product("Cocoa Mocha", "Coffee", "Espresso, cocoa, and steamed milk.", new BigDecimal("105.00"), null, true, null),
                    new Product("Butter Croissant", "Treats", "Flaky, golden, all-butter pastry.", new BigDecimal("65.00"), null, true, null),
                    new Product("Brown Butter Cookie", "Treats", "Soft-centered chocolate chip cookie.", new BigDecimal("55.00"), null, true, null)
                );
                products.saveAll(starter);
            }
            if (!profiles.existsById(1L)) {
                profiles.save(new OwnerProfile("Mark Justine C. Heguellina", "Para sa puso mong ginago.", "/kapeng-barako-logo.png"));
            }
            if (!settings.existsById(1L)) {
                String location = profiles.findById(1L).map(OwnerProfile::getLocation).orElse("Antipolo City, Rizal, Philippines");
                settings.save(new ShopSettings("Kapeng Barako", location, "(02) 8123 4567",
                    "09459608326", "Monday – Saturday", "8:00 AM – 8:00 PM"));
            }
        };
    }
}
