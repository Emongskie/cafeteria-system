package ph.kapengbarako.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class WorkspaceAccountRefreshFilter extends OncePerRequestFilter {
    private final WorkspaceAccountDetailsService users;
    private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();

    public WorkspaceAccountRefreshFilter(WorkspaceAccountDetailsService users) { this.users = users; }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
        String path = request.getServletPath();
        boolean protectedWorkspace = path.equals("/owner.html") || (path.startsWith("/api/") && !path.startsWith("/api/public/"));
        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        if (!protectedWorkspace || current == null || !current.isAuthenticated() || current instanceof AnonymousAuthenticationToken) {
            chain.doFilter(request, response);
            return;
        }
        try {
            UserDetails refreshed = users.loadUserByUsername(current.getName());
            if (!refreshed.isEnabled()) {
                logout.logout(request, response, current);
                reject(request, response);
                return;
            }
            var replacement = UsernamePasswordAuthenticationToken.authenticated(refreshed, null, refreshed.getAuthorities());
            replacement.setDetails(current.getDetails());
            SecurityContextHolder.getContext().setAuthentication(replacement);
        } catch (UsernameNotFoundException missing) {
            logout.logout(request, response, current);
            reject(request, response);
            return;
        }
        chain.doFilter(request, response);
    }

    private static void reject(HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (request.getServletPath().startsWith("/api/")) response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
        else response.sendRedirect("/login?error=access");
    }
}
