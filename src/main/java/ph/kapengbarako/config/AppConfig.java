package ph.kapengbarako.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AppConfig {
    public static final ZoneId PHILIPPINE_ZONE = ZoneId.of("Asia/Manila");

    @Bean
    Clock appClock() {
        return Clock.system(PHILIPPINE_ZONE);
    }

}
