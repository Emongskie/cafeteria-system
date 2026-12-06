package ph.kapengbarako.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import ph.kapengbarako.entity.PaymentRecord;

public interface PaymentRepository extends JpaRepository<PaymentRecord, Long> {
    Optional<PaymentRecord> findByOrder_OrderNumber(String orderNumber);
    Optional<PaymentRecord> findByProviderSessionId(String providerSessionId);
    Optional<PaymentRecord> findByProviderPaymentId(String providerPaymentId);
    List<PaymentRecord> findTop50ByOrderByCreatedAtDesc();
}
