package ph.kapengbarako.service;

import java.security.SecureRandom;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Resolves presentation-only online payment outcomes on the server. */
@Service
public class SimulatedPaymentService {
    private final SecureRandom random = new SecureRandom();
    private final double failureRate;

    public SimulatedPaymentService(@Value("${app.payment.simulated-failure-rate:0.0}") double failureRate) {
        if (failureRate < 0 || failureRate > 1) throw new IllegalArgumentException("Simulated payment failure rate must be between 0 and 1");
        this.failureRate = failureRate;
    }

    public boolean succeeds() { return random.nextDouble() >= failureRate; }
}

