package ph.kapengbarako.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.CreateStaffAccountInput;
import ph.kapengbarako.dto.ApiDtos.RecoverStaffUsernameInput;
import ph.kapengbarako.dto.ApiDtos.ResetStaffPasswordInput;
import ph.kapengbarako.dto.ApiDtos.VerifyStaffRecoveryInput;
import ph.kapengbarako.security.AccountAttemptLimiter;
import ph.kapengbarako.security.WorkspaceAccountService;

@RestController
public class PublicStaffAccountController {
    private final WorkspaceAccountService accounts;
    private final AccountAttemptLimiter limiter;

    public PublicStaffAccountController(WorkspaceAccountService accounts, AccountAttemptLimiter limiter) {
        this.accounts = accounts;
        this.limiter = limiter;
    }

    @PostMapping("/api/public/staff/register")
    public Object register(@Valid @RequestBody CreateStaffAccountInput input, HttpServletRequest request) {
        String client = request.getRemoteAddr();
        limiter.check("staff-register", client, 5);
        try {
            var account = accounts.createStaff(input);
            // Registration is a limited resource-creation action; successful submissions count too.
            limiter.recordAttempt("staff-register", client);
            return ResponseEntity.status(HttpStatus.CREATED).body(account);
        } catch (RuntimeException failure) {
            limiter.failure("staff-register", client);
            throw failure;
        }
    }

    @PostMapping("/api/public/staff/recover-username")
    public Object recoverUsername(@Valid @RequestBody RecoverStaffUsernameInput input, HttpServletRequest request) {
        String client = request.getRemoteAddr();
        limiter.check("staff-recover-username", client, 5);
        try {
            String username = accounts.recoverStaffUsername(input.fullName(), input.recoveryPasscode());
            limiter.success("staff-recover-username", client);
            return Map.of("username", username);
        } catch (ResponseStatusException failure) {
            limiter.failure("staff-recover-username", client);
            throw failure;
        }
    }

    @PostMapping("/api/public/staff/recovery/verify")
    public Object verifyRecovery(@Valid @RequestBody VerifyStaffRecoveryInput input, HttpServletRequest request) {
        String client = request.getRemoteAddr();
        limiter.check("staff-recover-password", client, 5);
        try {
            String token = accounts.verifyStaffRecovery(input.username(), input.recoveryPasscode());
            limiter.success("staff-recover-password", client);
            return Map.of("recoveryToken", token);
        } catch (ResponseStatusException failure) {
            limiter.failure("staff-recover-password", client);
            throw failure;
        }
    }

    @PostMapping("/api/public/staff/recovery/reset-password")
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody ResetStaffPasswordInput input, HttpServletRequest request) {
        String client = request.getRemoteAddr();
        limiter.check("staff-password-reset", client, 5);
        try {
            accounts.resetStaffPassword(input.recoveryToken(), input.password(), input.confirmPassword());
            limiter.success("staff-password-reset", client);
            return ResponseEntity.noContent().build();
        } catch (ResponseStatusException failure) {
            limiter.failure("staff-password-reset", client);
            throw failure;
        }
    }
}
