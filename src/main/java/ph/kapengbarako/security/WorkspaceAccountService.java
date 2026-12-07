package ph.kapengbarako.security;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.ChangePasswordInput;
import ph.kapengbarako.dto.ApiDtos.ChangeUsernameInput;
import ph.kapengbarako.dto.ApiDtos.CreateStaffAccountInput;
import ph.kapengbarako.dto.ApiDtos.WorkspaceAccountDto;
import ph.kapengbarako.dto.ApiDtos.WorkspaceIdentityDto;
import ph.kapengbarako.entity.WorkspaceAccount;
import ph.kapengbarako.repository.WorkspaceAccountRepository;

@Service
public class WorkspaceAccountService {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{3,40}");
    private final WorkspaceAccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final SessionRegistry sessions;

    public WorkspaceAccountService(WorkspaceAccountRepository accounts, PasswordEncoder passwordEncoder, SessionRegistry sessions) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
    }

    @Transactional(readOnly = true)
    public WorkspaceIdentityDto current(String usernameKey) {
        WorkspaceAccount account = findByKey(usernameKey);
        return new WorkspaceIdentityDto(account.getUsername(), account.getRole(), account.isEnabled(), account.getCreatedAt(), effectivePermissions(account));
    }

    @Transactional(readOnly = true)
    public String recoverOwnerUsername(String currentPassword) {
        return accounts.findAllByRoleOrderByCreatedAtAsc("OWNER").stream()
            .filter(account -> currentPassword != null && passwordEncoder.matches(currentPassword, account.getPasswordHash()))
            .map(WorkspaceAccount::getUsername)
            .findFirst()
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                "The password did not match an owner account."));
    }

    @Transactional(readOnly = true)
    public List<WorkspaceAccountDto> listStaff() {
        return accounts.findAllByRoleOrderByCreatedAtAsc("STAFF").stream().map(WorkspaceAccountService::dto).toList();
    }

    @Transactional
    public WorkspaceAccountDto createStaff(CreateStaffAccountInput input) {
        String username = validateUsername(input.username());
        String key = WorkspacePermissions.usernameKey(username);
        String password = validatePassword(input.password());
        if (!password.equals(input.confirmPassword())) throw badRequest("The password and confirmation do not match.");
        Set<String> permissions = WorkspacePermissions.normalize(input.permissions());
        if (permissions.isEmpty()) throw badRequest("Choose at least one permission for this staff account.");
        if (accounts.existsByUsernameKey(key)) throw conflict("That username is already in use.");
        WorkspaceAccount account = new WorkspaceAccount(username, key, passwordEncoder.encode(password), "STAFF", true,
            Instant.now(), permissions);
        try {
            return dto(accounts.saveAndFlush(account));
        } catch (DataIntegrityViolationException duplicate) {
            throw conflict("That username is already in use.");
        }
    }

    @Transactional
    public WorkspaceAccountDto setStaffEnabled(long id, boolean enabled) {
        WorkspaceAccount account = findStaff(id);
        account.setEnabled(enabled);
        WorkspaceAccountDto result = dto(accounts.save(account));
        expireSessions(account.getUsernameKey());
        return result;
    }

    @Transactional
    public WorkspaceAccountDto setStaffPermissions(long id, Set<String> rawPermissions) {
        WorkspaceAccount account = findStaff(id);
        Set<String> permissions = WorkspacePermissions.normalize(rawPermissions);
        if (permissions.isEmpty()) throw badRequest("Choose at least one permission for this staff account.");
        account.replacePermissions(permissions);
        WorkspaceAccountDto result = dto(accounts.save(account));
        expireSessions(account.getUsernameKey());
        return result;
    }

    @Transactional
    public void resetStaffPassword(long id, String password, String confirmPassword) {
        WorkspaceAccount account = findStaff(id);
        String validated = validatePassword(password);
        if (!validated.equals(confirmPassword)) throw badRequest("The password and confirmation do not match.");
        if (passwordEncoder.matches(validated, account.getPasswordHash())) throw badRequest("Choose a new password that is different from the current one.");
        account.changePasswordHash(passwordEncoder.encode(validated));
        accounts.save(account);
        expireSessions(account.getUsernameKey());
    }

    @Transactional
    public void changeUsername(String usernameKey, ChangeUsernameInput input) {
        WorkspaceAccount account = findByKey(usernameKey);
        verifyCurrentPassword(account, input.currentPassword());
        String username = validateUsername(input.newUsername());
        String key = WorkspacePermissions.usernameKey(username);
        if (key.equals(account.getUsernameKey())) throw badRequest("Enter a different username.");
        if (accounts.existsByUsernameKeyAndIdNot(key, account.getId())) throw conflict("That username is already in use.");
        account.changeUsername(username, key);
        try {
            accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException duplicate) {
            throw conflict("That username is already in use.");
        }
        expireSessions(usernameKey);
    }

    @Transactional
    public void changePassword(String usernameKey, ChangePasswordInput input) {
        WorkspaceAccount account = findByKey(usernameKey);
        verifyCurrentPassword(account, input.currentPassword());
        String password = validatePassword(input.newPassword());
        if (!password.equals(input.confirmPassword())) throw badRequest("The new password and confirmation do not match.");
        if (passwordEncoder.matches(password, account.getPasswordHash())) throw badRequest("Choose a new password that is different from the current one.");
        account.changePasswordHash(passwordEncoder.encode(password));
        accounts.save(account);
        expireSessions(usernameKey);
    }

    public void expireSessions(String usernameKey) {
        String key = WorkspacePermissions.usernameKey(usernameKey);
        for (Object principal : sessions.getAllPrincipals()) {
            if (principal instanceof UserDetails details && key.equals(WorkspacePermissions.usernameKey(details.getUsername()))) {
                for (SessionInformation information : sessions.getAllSessions(principal, true)) information.expireNow();
            }
        }
    }

    private WorkspaceAccount findByKey(String usernameKey) {
        return accounts.findByUsernameKey(WorkspacePermissions.usernameKey(usernameKey))
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Workspace account not found"));
    }

    private WorkspaceAccount findStaff(long id) {
        WorkspaceAccount account = accounts.findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Staff account not found"));
        if (!"STAFF".equals(account.getRole())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only staff accounts can be changed here.");
        return account;
    }

    private void verifyCurrentPassword(WorkspaceAccount account, String currentPassword) {
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, account.getPasswordHash()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The current password is incorrect.");
    }

    private static String validateUsername(String input) {
        String value = input == null ? "" : input.trim();
        if (!USERNAME.matcher(value).matches()) throw badRequest("Username must be 3–40 characters using letters, numbers, dots, underscores, or hyphens.");
        return value;
    }

    private static String validatePassword(String input) {
        String value = input == null ? "" : input;
        int bytes = value.getBytes(StandardCharsets.UTF_8).length;
        if (value.length() < 12 || bytes > 72 || !value.matches("(?s).*[A-Za-z].*") || !value.matches("(?s).*\\d.*"))
            throw badRequest("Use a password with at least 12 characters, a letter, and a number (maximum 72 UTF-8 bytes). ");
        return value;
    }

    private static Set<String> effectivePermissions(WorkspaceAccount account) {
        return "OWNER".equals(account.getRole()) ? Set.copyOf(WorkspacePermissions.ALL) : account.getPermissions();
    }

    private static WorkspaceAccountDto dto(WorkspaceAccount account) {
        return new WorkspaceAccountDto(account.getId(), account.getUsername(), account.getRole(), account.isEnabled(),
            account.getCreatedAt(), effectivePermissions(account).stream().sorted(Comparator.naturalOrder()).toList());
    }

    private static ResponseStatusException badRequest(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
    private static ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
}
