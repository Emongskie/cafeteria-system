package ph.kapengbarako.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ph.kapengbarako.security.WorkspaceAccountRefreshFilter;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    SessionRegistry sessionRegistry() { return new SessionRegistryImpl(); }

    @Bean
    HttpSessionEventPublisher httpSessionEventPublisher() { return new HttpSessionEventPublisher(); }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SessionRegistry sessionRegistry,
                                            WorkspaceAccountRefreshFilter accountRefreshFilter) throws Exception {
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfRepository.setCookiePath("/");
        http
            .csrf(csrf -> csrf.csrfTokenRepository(csrfRepository)
                .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler())
                .ignoringRequestMatchers("/api/webhooks/**"))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/login/**").permitAll()
                .requestMatchers(HttpMethod.GET, "/downloads/kapeng-barako.apk").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/public/workspace/recover-username").permitAll()
                .requestMatchers("/", "/index.html", "/app.js", "/app.css", "/sw.js", "/pwa.js", "/splash.js", "/splash.css", "/icon.svg", "/pwa-icon-192.png", "/pwa-icon-512.png", "/pwa-icon-maskable-192.png", "/pwa-icon-maskable-512.png", "/kapeng-barako-logo.png", "/feedback-qr.png", "/manifest.webmanifest", "/favicon.ico", "/login.html", "/login.css", "/login.js", "/shop.css", "/shop.js", "/track.html", "/track.css", "/track.js").permitAll()
                .requestMatchers(HttpMethod.GET, "/coffee-pour.mp4").permitAll()
                .requestMatchers(HttpMethod.GET, "/coffee-commercial.mp4").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/public/products", "/api/public/business", "/api/public/orders/**", "/api/public/media/**", "/api/csrf").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/public/orders").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/public/orders/track/*/receipt", "/api/public/orders/track/*/cancel").permitAll()
                .requestMatchers("/api/webhooks/**", "/error", "/healthz").permitAll()
                .requestMatchers("/api/workspace/accounts/**").hasRole("OWNER")
                .requestMatchers("/api/workspace/me/**").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/dashboard").hasAnyAuthority("ROLE_OWNER", "PERM_DASHBOARD")
                .requestMatchers(HttpMethod.GET, "/api/products").hasAnyAuthority("ROLE_OWNER", "PERM_PRODUCTS", "PERM_INVENTORY")
                .requestMatchers(HttpMethod.GET, "/api/orders", "/api/orders/*", "/api/orders/*/receipt").hasAnyAuthority("ROLE_OWNER", "PERM_ORDERS")
                .requestMatchers(HttpMethod.GET, "/api/order-history", "/api/order-history/*/receipt").hasAnyAuthority("ROLE_OWNER", "PERM_HISTORY")
                .requestMatchers(HttpMethod.GET, "/api/payments").hasAnyAuthority("ROLE_OWNER", "PERM_ORDERS")
                .requestMatchers("/api/products/**").hasAnyAuthority("ROLE_OWNER", "PERM_PRODUCTS")
                .requestMatchers("/api/orders/**").hasAnyAuthority("ROLE_OWNER", "PERM_ORDERS")
                .requestMatchers("/api/supplies/**").hasAnyAuthority("ROLE_OWNER", "PERM_SUPPLIES", "PERM_INVENTORY")
                .requestMatchers("/api/sales-report").hasAnyAuthority("ROLE_OWNER", "PERM_REPORTS")
                .requestMatchers("/api/customers/**").hasAnyAuthority("ROLE_OWNER", "PERM_CUSTOMERS")
                .requestMatchers("/api/profile", "/api/profile/**", "/api/settings").hasAnyAuthority("ROLE_OWNER", "PERM_SETTINGS")
                .anyRequest().authenticated())
            .formLogin(form -> form.loginPage("/login").loginProcessingUrl("/login").permitAll().defaultSuccessUrl("/owner.html?splash=1", true))
            .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
            .exceptionHandling(exceptions -> exceptions
                .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                    request -> request.getServletPath().startsWith("/api/")))
            .sessionManagement(session -> session.sessionFixation(fixation -> fixation.migrateSession())
                .maximumSessions(-1).sessionRegistry(sessionRegistry))
            .addFilterAfter(accountRefreshFilter, AnonymousAuthenticationFilter.class);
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

