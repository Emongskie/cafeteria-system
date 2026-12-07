package ph.kapengbarako.service;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class CustomerIdentityMigration implements ApplicationRunner {
    private final CustomerIdentityBackfill backfill;
    public CustomerIdentityMigration(CustomerIdentityBackfill backfill) { this.backfill = backfill; }
    @Override public void run(ApplicationArguments args) { backfill.migrateExistingOrders(); }
}
