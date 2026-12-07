package ph.kapengbarako.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class CacheHeadersFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String path = request.getRequestURI();
        boolean api = path.startsWith("/api/");
        boolean html = path.equals("/") || path.endsWith(".html") || path.equals("/login");
        boolean serviceWorker = path.equals("/sw.js");
        boolean staticAsset = path.matches(".*\\.(css|js|png|jpe?g|svg|webmanifest|ico)$");
        if (api || path.equals("/track.html")) response.setHeader("Cache-Control", "no-store, private");
        else if (html || serviceWorker) response.setHeader("Cache-Control", "no-cache, max-age=0, must-revalidate");
        else if (staticAsset && request.getParameter("v") != null)
            response.setHeader("Cache-Control", "public, max-age=31536000, immutable");
        else if (staticAsset) response.setHeader("Cache-Control", "public, max-age=0, must-revalidate");
        chain.doFilter(request, response);
    }
}
