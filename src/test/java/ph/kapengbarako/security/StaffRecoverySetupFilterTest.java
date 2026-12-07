package ph.kapengbarako.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class StaffRecoverySetupFilterTest {
    private final StaffRecoverySetupFilter filter = new StaffRecoverySetupFilter();

    @AfterEach void clearContext() { SecurityContextHolder.clearContext(); }

    @Test void legacyStaffCannotUseWorkspaceApiBeforeSettingTheirRecoveryPasscode() throws Exception {
        authenticateLegacyStaff();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/orders");
        request.setServletPath("/api/orders");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicBoolean continued = new AtomicBoolean();

        filter.doFilter(request, response, (req, res) -> continued.set(true));

        assertEquals(403, response.getStatus());
        assertFalse(continued.get());
        assertTrue(response.getContentAsString().contains("Create your permanent recovery passcode"));
    }

    @Test void legacyStaffCanLoadIdentityAndSubmitOnlyTheRecoverySetup() throws Exception {
        authenticateLegacyStaff();
        MockHttpServletRequest identity = new MockHttpServletRequest("GET", "/api/workspace/me");
        identity.setServletPath("/api/workspace/me");
        MockHttpServletResponse identityResponse = new MockHttpServletResponse();
        AtomicBoolean identityContinued = new AtomicBoolean();
        filter.doFilter(identity, identityResponse, (req, res) -> identityContinued.set(true));

        MockHttpServletRequest setup = new MockHttpServletRequest("POST", "/api/workspace/me/recovery-passcode");
        setup.setServletPath("/api/workspace/me/recovery-passcode");
        MockHttpServletResponse setupResponse = new MockHttpServletResponse();
        AtomicBoolean setupContinued = new AtomicBoolean();
        filter.doFilter(setup, setupResponse, (req, res) -> setupContinued.set(true));

        assertTrue(identityContinued.get());
        assertTrue(setupContinued.get());
        assertEquals(200, setupResponse.getStatus());
    }

    private static void authenticateLegacyStaff() {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
            "legacy", "", List.of(new SimpleGrantedAuthority("ROLE_STAFF"),
                new SimpleGrantedAuthority("PERM_RECOVERY_SETUP_REQUIRED"))));
    }
}
