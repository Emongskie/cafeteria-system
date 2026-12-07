package ph.kapengbarako.service;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ph.kapengbarako.entity.CustomerRecord;
import ph.kapengbarako.entity.ShopOrder;
import ph.kapengbarako.repository.CustomerRecordRepository;
import ph.kapengbarako.repository.CustomerRepository;
import ph.kapengbarako.repository.OrderRepository;

@Service
public class CustomerIdentityBackfill {
    private final CustomerRepository legacyCustomers;
    private final CustomerRecordRepository customers;
    private final OrderRepository orders;

    public CustomerIdentityBackfill(CustomerRepository legacyCustomers, CustomerRecordRepository customers,
                                    OrderRepository orders) {
        this.legacyCustomers = legacyCustomers; this.customers = customers; this.orders = orders;
    }

    @Transactional
    public void migrateExistingOrders() {
        List<CustomerRecord> all = new ArrayList<>(customers.findAll());
        for (var legacy : legacyCustomers.findAllByOrderByCreatedAtDesc()) {
            String normalized = OrderService.customerKey(legacy.getContactNumber());
            if (findExact(all, legacy.getName(), normalized) == null) {
                CustomerRecord created = customers.save(new CustomerRecord(legacy.getName(), legacy.getContactNumber(), normalized));
                all.add(created);
            }
        }
        for (ShopOrder order : orders.findAllByOrderByCreatedAtDesc()) {
            if (order.getCustomer() != null) continue;
            String name = order.getCustomerName() == null || order.getCustomerName().isBlank() ? "Customer" : order.getCustomerName().trim();
            String contact = order.getContactNumber() == null ? "" : order.getContactNumber().trim();
            String normalized = OrderService.customerKey(contact);
            CustomerRecord profile = findExact(all, name, normalized);
            if (profile == null) {
                profile = customers.save(new CustomerRecord(name, contact, normalized));
                all.add(profile);
            }
            order.setCustomer(profile);
        }
    }

    private static CustomerRecord findExact(List<CustomerRecord> rows, String name, String normalizedContact) {
        return rows.stream().filter(row -> row.getName().equalsIgnoreCase(name)
            && row.getNormalizedContact().equals(normalizedContact)).findFirst().orElse(null);
    }
}
