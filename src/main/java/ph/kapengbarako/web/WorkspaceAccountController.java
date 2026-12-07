package ph.kapengbarako.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ph.kapengbarako.dto.ApiDtos.ChangePasswordInput;
import ph.kapengbarako.dto.ApiDtos.ChangeUsernameInput;
import ph.kapengbarako.dto.ApiDtos.CreateStaffAccountInput;
import ph.kapengbarako.dto.ApiDtos.StaffPasswordResetInput;
import ph.kapengbarako.dto.ApiDtos.WorkspaceAccountStatusInput;
import ph.kapengbarako.dto.ApiDtos.WorkspacePermissionsInput;
import ph.kapengbarako.security.WorkspaceAccountService;

@RestController
@RequestMapping("/api/workspace")
public class WorkspaceAccountController {
    private final WorkspaceAccountService accounts;
    private final SecurityContextLogoutHandler logout = new SecurityContextLogoutHandler();

    public WorkspaceAccountController(WorkspaceAccountService accounts) { this.accounts = accounts; }

    @GetMapping("/me")
    public Object current(Authentication authentication) { return accounts.current(authentication.getName()); }

    @GetMapping("/accounts")
    public Object listStaff() { return accounts.listStaff(); }

    @PostMapping("/accounts")
    public Object createStaff(@Valid @RequestBody CreateStaffAccountInput input) { return accounts.createStaff(input); }

    @PatchMapping("/accounts/{id}/status")
    public Object setStatus(@PathVariable long id, @Valid @RequestBody WorkspaceAccountStatusInput input) {
        return accounts.setStaffEnabled(id, input.enabled());
    }

    @PatchMapping("/accounts/{id}/permissions")
    public Object setPermissions(@PathVariable long id, @Valid @RequestBody WorkspacePermissionsInput input) {
        return accounts.setStaffPermissions(id, input.permissions());
    }

    @PutMapping("/accounts/{id}/password")
    public ResponseEntity<Void> resetStaffPassword(@PathVariable long id, @Valid @RequestBody StaffPasswordResetInput input) {
        accounts.resetStaffPassword(id, input.password(), input.confirmPassword());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/me/username")
    public ResponseEntity<Void> changeUsername(@Valid @RequestBody ChangeUsernameInput input, Authentication authentication,
                                                HttpServletRequest request, HttpServletResponse response) {
        accounts.changeUsername(authentication.getName(), input);
        logout.logout(request, response, authentication);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/me/password")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordInput input, Authentication authentication,
                                                HttpServletRequest request, HttpServletResponse response) {
        accounts.changePassword(authentication.getName(), input);
        logout.logout(request, response, authentication);
        return ResponseEntity.noContent().build();
    }
}
