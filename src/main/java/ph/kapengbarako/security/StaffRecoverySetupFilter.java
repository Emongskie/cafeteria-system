package ph.kapengbarako.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Keeps legacy Staff accounts with no recovery passcode out of workspace APIs until setup is complete. */
@Component
public class StaffRecoverySetupFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        String path = request.getServletPath();
        boolean setupRequired = authentication != null && authentication.isAuthenticated()
            && authentication.getAuthorities().stream().anyMatch(a -> "PERM_RECOVERY_SETUP_REQUIRED".equals(a.getAuthority()));
        boolean allowedSetupRequest = path.equals("/api/csrf") || path.equals("/api/workspace/me")
            || path.equals("/api/workspace/me/recovery-passcode");
        if (setupRequired && path.startsWith("/api/") && !allowedSetupRequest) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json");
            response.getWriter().write("{\"message\":\"Create your permanent recovery passcode before using the Staff Workspace.\"}");
            return;
        }
        chain.doFilter(request, response);
    }
}
