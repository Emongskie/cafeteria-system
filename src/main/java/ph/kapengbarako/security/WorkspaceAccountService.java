package ph.kapengbarako.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashSet;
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
import ph.kapengbarako.dto.ApiDtos.SetStaffRecoveryPasscodeInput;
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
    private final SecureRandom secureRandom = new SecureRandom();

    public WorkspaceAccountService(WorkspaceAccountRepository accounts, PasswordEncoder passwordEncoder, SessionRegistry sessions) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.sessions = sessions;
    }

    @Transactional(readOnly = true)
    public WorkspaceIdentityDto current(String usernameKey) {
        WorkspaceAccount account = findByKey(usernameKey);
        return new WorkspaceIdentityDto(account.getUsername(), safeFullName(account), account.getRole(), account.isEnabled(),
            account.getRecoveryPasscodeHash() != null, account.getCreatedAt(), effectivePermissions(account));
    }

    @Transactional(readOnly = true)
    public List<WorkspaceAccountDto> listStaff() {
        return accounts.findAllByRoleOrderByCreatedAtAsc("STAFF").stream().map(WorkspaceAccountService::dto).toList();
    }

    @Transactional
    public WorkspaceAccountDto createStaff(CreateStaffAccountInput input) {
        String fullName = validateFullName(input.fullName());
        String username = validateUsername(input.username());
        String key = WorkspacePermissions.usernameKey(username);
        String password = validatePassword(input.password());
        if (!password.equals(input.confirmPassword())) throw badRequest("The password and confirmation do not match.");
        String passcode = validateRecoveryPasscode(input.recoveryPasscode());
        if (!passcode.equals(input.confirmRecoveryPasscode())) throw badRequest("The recovery passcodes do not match.");
        if (accounts.existsByUsernameKey(key)) throw conflict("That username is already in use.");
        WorkspaceAccount account = new WorkspaceAccount(fullName, username, key, passwordEncoder.encode(password),
            passwordEncoder.encode(passcode), "STAFF", true, Instant.now(), Set.of());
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
        if (!enabled) account.setPasswordRecoveryGrant(null, null);
        WorkspaceAccountDto result = dto(accounts.save(account));
        expireSessions(account.getUsernameKey());
        return result;
    }

    @Transactional
    public WorkspaceAccountDto setStaffPermissions(long id, Set<String> rawPermissions) {
        WorkspaceAccount account = findStaff(id);
        Set<String> permissions = WorkspacePermissions.normalizeRestricted(rawPermissions);
        account.replacePermissions(permissions);
        WorkspaceAccountDto result = dto(accounts.save(account));
        expireSessions(account.getUsernameKey());
        return result;
    }

    @Transactional
    public void changeUsername(String usernameKey, ChangeUsernameInput input) {
        WorkspaceAccount account = requireStaff(findByKey(usernameKey));
        verifyCurrentPassword(account, input.currentPassword());
        String username = validateUsername(input.newUsername());
        String key = WorkspacePermissions.usernameKey(username);
        if (key.equals(account.getUsernameKey())) throw badRequest("Enter a different username.");
        if (accounts.existsByUsernameKeyAndIdNot(key, account.getId())) throw conflict("That username is already in use.");
        account.changeUsername(username, key);
        account.setPasswordRecoveryGrant(null, null);
        try {
            accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException duplicate) {
            throw conflict("That username is already in use.");
        }
        expireSessions(usernameKey);
    }

    @Transactional
    public void changePassword(String usernameKey, ChangePasswordInput input) {
        WorkspaceAccount account = requireStaff(findByKey(usernameKey));
        verifyCurrentPassword(account, input.currentPassword());
        String password = validatePassword(input.newPassword());
        if (!password.equals(input.confirmPassword())) throw badRequest("The new password and confirmation do not match.");
        if (passwordEncoder.matches(password, account.getPasswordHash())) throw badRequest("Choose a new password that is different from the current one.");
        account.changePasswordHash(passwordEncoder.encode(password));
        account.setPasswordRecoveryGrant(null, null);
        accounts.save(account);
        expireSessions(usernameKey);
    }

    @Transactional
    public WorkspaceIdentityDto setInitialRecoveryPasscode(String usernameKey, SetStaffRecoveryPasscodeInput input) {
        WorkspaceAccount account = requireStaff(findByKey(usernameKey));
        verifyCurrentPassword(account, input.currentPassword());
        if (account.getRecoveryPasscodeHash() != null) throw conflict("Your recovery passcode is already set and cannot be changed.");
        String passcode = validateRecoveryPasscode(input.recoveryPasscode());
        if (!passcode.equals(input.confirmRecoveryPasscode())) throw badRequest("The recovery passcodes do not match.");
        account.setRecoveryPasscodeHash(passwordEncoder.encode(passcode));
        accounts.save(account);
        return current(account.getUsernameKey());
    }

    @Transactional(readOnly = true)
    public String recoverStaffUsername(String fullName, String recoveryPasscode) {
        String normalizedName = normalizeFullName(fullName);
        if (normalizedName.isEmpty() || recoveryPasscode == null) throw recoveryDenied();
        List<WorkspaceAccount> matches = accounts.findAllByRoleOrderByCreatedAtAsc("STAFF").stream()
            .filter(account -> account.isEnabled() && account.getRecoveryPasscodeHash() != null
                && normalizeFullName(safeFullName(account)).equals(normalizedName)
                && passwordEncoder.matches(recoveryPasscode, account.getRecoveryPasscodeHash()))
            .toList();
        if (matches.size() != 1) throw recoveryDenied();
        return matches.getFirst().getUsername();
    }

    @Transactional
    public String verifyStaffRecovery(String username, String recoveryPasscode) {
        WorkspaceAccount account = accounts.findByUsernameKey(WorkspacePermissions.usernameKey(username)).orElse(null);
        if (account == null || !"STAFF".equals(account.getRole()) || !account.isEnabled()
            || account.getRecoveryPasscodeHash() == null || recoveryPasscode == null
            || !passwordEncoder.matches(recoveryPasscode, account.getRecoveryPasscodeHash())) throw recoveryDenied();
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        account.setPasswordRecoveryGrant(hashToken(token), OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(10));
        accounts.save(account);
        return token;
    }

    @Transactional
    public void resetStaffPassword(String recoveryToken, String password, String confirmPassword) {
        String validated = validatePassword(password);
        if (!validated.equals(confirmPassword)) throw badRequest("The password and confirmation do not match.");
        String tokenHash = hashToken(recoveryToken == null ? "" : recoveryToken);
        WorkspaceAccount account = accounts.findForPasswordRecovery(tokenHash).orElseThrow(WorkspaceAccountService::recoveryDenied);
        if (!"STAFF".equals(account.getRole()) || !account.isEnabled()
            || account.getPasswordRecoveryTokenExpiresAt() == null
            || account.getPasswordRecoveryTokenExpiresAt().isBefore(OffsetDateTime.now(ZoneOffset.UTC))) throw recoveryDenied();
        account.changePasswordHash(passwordEncoder.encode(validated));
        account.setPasswordRecoveryGrant(null, null);
        accounts.save(account);
        expireSessions(account.getUsernameKey());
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

    private WorkspaceAccount requireStaff(WorkspaceAccount account) {
        if (!"STAFF".equals(account.getRole())) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Owner credentials are fixed and cannot be changed here.");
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

    private static String validateFullName(String input) {
        String value = input == null ? "" : input.trim().replaceAll("\\s+", " ");
        if (value.isBlank() || value.length() > 120) throw badRequest("Enter your full name (up to 120 characters).");
        return value;
    }

    private static String validatePassword(String input) {
        String value = input == null ? "" : input;
        int bytes = value.getBytes(StandardCharsets.UTF_8).length;
        if (value.length() < 12 || bytes > 72 || !value.matches("(?s).*[A-Za-z].*") || !value.matches("(?s).*\\d.*"))
            throw badRequest("Use a password with at least 12 characters, a letter, and a number (maximum 72 UTF-8 bytes). ");
        return value;
    }

    private static String validateRecoveryPasscode(String input) {
        String value = input == null ? "" : input;
        int bytes = value.getBytes(StandardCharsets.UTF_8).length;
        if (value.trim().length() < 8 || bytes > 72) throw badRequest("Use a recovery passcode with at least 8 characters (maximum 72 UTF-8 bytes).");
        return value;
    }

    private static String normalizeFullName(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static String safeFullName(WorkspaceAccount account) {
        return account.getFullName() == null || account.getFullName().isBlank() ? account.getUsername() : account.getFullName();
    }

    private static WorkspaceAccountDto dto(WorkspaceAccount account) {
        return new WorkspaceAccountDto(account.getId(), safeFullName(account), account.getUsername(), account.getRole(), account.isEnabled(),
            account.getCreatedAt(), effectivePermissions(account).stream().sorted(Comparator.naturalOrder()).toList());
    }

    private static Set<String> effectivePermissions(WorkspaceAccount account) {
        if ("OWNER".equals(account.getRole())) return Set.copyOf(WorkspacePermissions.ALL);
        Set<String> effective = new HashSet<>(WorkspacePermissions.DEFAULT_STAFF);
        effective.addAll(WorkspacePermissions.normalizeRestricted(account.getPermissions()));
        return Set.copyOf(effective);
    }

    private static String hashToken(String token) {
        try { return Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
        catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private static ResponseStatusException recoveryDenied() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "We could not verify that Staff account. Check the details and try again.");
    }

    private static ResponseStatusException badRequest(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
    private static ResponseStatusException conflict(String message) { return new ResponseStatusException(HttpStatus.CONFLICT, message); }
}
