package ph.kapengbarako.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    UserDetailsService ownerUser(@Value("${app.security.username:owner}") String username,
                                 @Value("${app.security.password:}") String password,
                                 Environment environment, PasswordEncoder encoder) {
        boolean production = java.util.Arrays.asList(environment.getActiveProfiles()).contains("prod");
        if (password.isBlank() || (production && password.length() < 14)) {
            throw new IllegalStateException("Set OWNER_PASSWORD to a unique password of at least 14 characters before starting the public app.");
        }
        return new InMemoryUserDetailsManager(User.withUsername(username)
            .password(encoder.encode(password)).roles("OWNER").build());
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookiePath("/");
        http
            .csrf(csrf -> csrf.csrfTokenRepository(csrfRepository)
                .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                .ignoringRequestMatchers("/api/webhooks/**"))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/login/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/downloads/kapeng-barako.apk").permitAll()
                .requestMatchers("/", "/index.html", "/app.js", "/app.css", "/sw.js", "/pwa.js", "/icon.svg", "/pwa-icon-192.png", "/pwa-icon-512.png", "/pwa-icon-maskable-192.png", "/pwa-icon-maskable-512.png", "/kapeng-barako-logo.png", "/feedback-qr.png", "/manifest.webmanifest", "/favicon.ico", "/login.html", "/login.css", "/login.js", "/shop.css", "/shop.js", "/track.html", "/track.css", "/track.js").permitAll()
                .requestMatchers(HttpMethod.GET, "/coffee-pour.mp4").permitAll()
                .requestMatchers(HttpMethod.GET, "/coffee-commercial.mp4").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/public/products", "/api/public/business", "/api/public/orders/**", "/api/public/media/**", "/api/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/public/orders").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/public/orders/track/*/receipt", "/api/public/orders/track/*/cancel").permitAll()
                .requestMatchers("/api/webhooks/**", "/error", "/healthz").permitAll()
                .anyRequest().authenticated())
            .formLogin(form -> form.loginPage("/login").loginProcessingUrl("/login").permitAll().defaultSuccessUrl("/owner.html", true))
            .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
            .exceptionHandling(exceptions -> exceptions
                .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                    request -> request.getServletPath().startsWith("/api/")))
            .sessionManagement(session -> session.sessionFixation(fixation -> fixation.migrateSession()));
        return http.build();
    }

    private static final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {
        private final CsrfTokenRequestAttributeHandler plain = new CsrfTokenRequestAttributeHandler();

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response,
                           java.util.function.Supplier<CsrfToken> csrfToken) {
            plain.handle(request, response, csrfToken);
            csrfToken.get(); // Materialize the token so the browser receives the XSRF-TOKEN cookie.
        }

        @Override
        public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
            String header = request.getHeader(csrfToken.getHeaderName());
            if (header != null && !header.isBlank()) return header;
            return plain.resolveCsrfTokenValue(request, csrfToken);
        }
    }
}

