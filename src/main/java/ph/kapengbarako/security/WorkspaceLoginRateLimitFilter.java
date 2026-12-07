package ph.kapengbarako.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class WorkspaceLoginRateLimitFilter extends OncePerRequestFilter {
    private final AccountAttemptLimiter limiter;

    public WorkspaceLoginRateLimitFilter(AccountAttemptLimiter limiter) { this.limiter = limiter; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        if (!"POST".equalsIgnoreCase(request.getMethod()) || !"/login".equals(request.getServletPath())) {
            chain.doFilter(request, response);
            return;
        }
        String client = request.getRemoteAddr();
        try { limiter.check("login", client, 10); }
        catch (org.springframework.web.server.ResponseStatusException limited) {
            String path = "STAFF".equalsIgnoreCase(request.getParameter("workspaceRole")) ? "/staff-login" : "/login";
            response.sendRedirect(path + "?error=rate-limit");
            return;
        }
        chain.doFilter(request, response);
    }
}
