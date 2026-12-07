package ph.kapengbarako.web;

import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import ph.kapengbarako.dto.ApiDtos.RecoverOwnerUsernameInput;
import ph.kapengbarako.security.WorkspaceAccountService;

@RestController
public class PublicWorkspaceRecoveryController {
    private final WorkspaceAccountService accounts;

    public PublicWorkspaceRecoveryController(WorkspaceAccountService accounts) { this.accounts = accounts; }

    @PostMapping("/api/public/workspace/recover-username")
    public Object recoverOwnerUsername(@Valid @RequestBody RecoverOwnerUsernameInput input) {
        return Map.of("username", accounts.recoverOwnerUsername(input.currentPassword()));
    }
}
