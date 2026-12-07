package ph.kapengbarako.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.ChangePasswordInput;
import ph.kapengbarako.dto.ApiDtos.ChangeUsernameInput;
import ph.kapengbarako.dto.ApiDtos.CreateStaffAccountInput;
import ph.kapengbarako.dto.ApiDtos.SetStaffRecoveryPasscodeInput;
import ph.kapengbarako.entity.WorkspaceAccount;
import ph.kapengbarako.repository.WorkspaceAccountRepository;

@DataJpaTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:workspace-accounts;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
class WorkspaceAccountPersistenceTest {
    private static final String STAFF_PASSWORD = "A secure sample password 19";
    private static final String STAFF_PASSCODE = "One safe passcode 28";
    @Autowired TestEntityManager entityManager;
    @Autowired WorkspaceAccountRepository accounts;
    private BCryptPasswordEncoder encoder;
    private WorkspaceAccountService service;

    @BeforeEach void setUp() {
        encoder = new BCryptPasswordEncoder();
        service = new WorkspaceAccountService(accounts, encoder, new SessionRegistryImpl());
    }

    private CreateStaffAccountInput registration(String name, String username, String password, String passcode) {
        return new CreateStaffAccountInput(name, username, password, password, passcode, passcode);
    }

    @Test void staffCredentialsAndRecoveryCodeAreHashedAndDefaultPermissionsAreAutomatic() {
        var created = service.createStaff(registration("Barista One", "barista.one", STAFF_PASSWORD, STAFF_PASSCODE));
        entityManager.flush();
        entityManager.clear();

        var persisted = accounts.findById(created.id()).orElseThrow();
        assertEquals("STAFF", persisted.getRole());
        assertEquals("Barista One", persisted.getFullName());
        assertTrue(persisted.isEnabled());
        assertNotEquals(STAFF_PASSWORD, persisted.getPasswordHash());
        assertNotEquals(STAFF_PASSCODE, persisted.getRecoveryPasscodeHash());
        assertTrue(encoder.matches(STAFF_PASSWORD, persisted.getPasswordHash()));
        assertTrue(encoder.matches(STAFF_PASSCODE, persisted.getRecoveryPasscodeHash()));
        assertTrue(persisted.getPermissions().isEmpty());
        assertEquals(Set.of("DASHBOARD", "HISTORY", "REPORTS", "CUSTOMERS", "ACCOUNT"),
            Set.copyOf(service.current("barista.one").permissions()));
        assertEquals("barista.one", accounts.findByUsernameKey("barista.one").orElseThrow().getUsername());
    }

    @Test void duplicateUsernamesAndUnrestrictedStaffPageGrantsAreRejected() {
        var staff = service.createStaff(registration("Barista One", "barista.one", STAFF_PASSWORD, STAFF_PASSCODE));
        assertThrows(ResponseStatusException.class,
            () -> service.createStaff(registration("Barista Two", "BARISTA.ONE", "A secure sample password 20", STAFF_PASSCODE)));
        assertThrows(ResponseStatusException.class, () -> service.setStaffPermissions(staff.id(), Set.of("OWNER", "ACCOUNT")));
        assertFalse(accounts.findByUsernameKey("barista.two").isPresent());
    }

    @Test void firstOwnerIsCreatedAsMarkAndUsesABcryptHash() {
        new WorkspaceAccountBootstrap(accounts, encoder, "CoffeeOwner", "Initial owner password 19")
            .run(new DefaultApplicationArguments());
        entityManager.flush();
        entityManager.clear();

        var owner = accounts.findByUsernameKey("mark").orElseThrow();
        assertEquals("Mark", owner.getUsername());
        assertEquals("OWNER", owner.getRole());
        assertTrue(encoder.matches("Initial owner password 19", owner.getPasswordHash()));
        assertNotEquals("Initial owner password 19", owner.getPasswordHash());
        assertEquals(Set.copyOf(WorkspacePermissions.ALL), owner.getPermissions());
    }

    @Test void ownerUsernameMigrationPreservesTheAccountIdAndPasswordHash() {
        String originalHash = encoder.encode("Existing owner password 19");
        var original = accounts.saveAndFlush(new WorkspaceAccount("Mark_De_Salsala.", "mark_de_salsala.", originalHash,
            "OWNER", true, Instant.now(), Set.copyOf(WorkspacePermissions.ALL)));
        Long originalId = original.getId();

        new WorkspaceAccountBootstrap(accounts, encoder, "ignored", "ignored environment password")
            .run(new DefaultApplicationArguments());
        entityManager.flush();
        entityManager.clear();

        var migrated = accounts.findByUsernameKey("mark").orElseThrow();
        assertEquals(originalId, migrated.getId());
        assertEquals("Mark", migrated.getUsername());
        assertEquals(originalHash, migrated.getPasswordHash());
        assertTrue(encoder.matches("Existing owner password 19", migrated.getPasswordHash()));
        assertFalse(encoder.matches("ignored environment password", migrated.getPasswordHash()));
        assertFalse(accounts.findByUsernameKey("mark_de_salsala.").isPresent());
        assertEquals(1, accounts.count());
    }

    @Test void ownerCannotChangeItsUsernameOrPasswordThroughStaffSecurityEndpoints() {
        accounts.saveAndFlush(new WorkspaceAccount("Mark", "mark", encoder.encode("Existing owner password 19"),
            "OWNER", true, Instant.now(), Set.copyOf(WorkspacePermissions.ALL)));
        assertThrows(ResponseStatusException.class,
            () -> service.changeUsername("mark", new ChangeUsernameInput("Existing owner password 19", "new.owner")));
        assertThrows(ResponseStatusException.class,
            () -> service.changePassword("mark", new ChangePasswordInput("Existing owner password 19",
                "New secure owner password 20", "New secure owner password 20")));
    }

    @Test void existingStaffMustSetARecoveryPasscodeOnceBeforeUsingWorkspace() {
        var legacy = accounts.saveAndFlush(new WorkspaceAccount("legacy.staff", "legacy.staff",
            encoder.encode("Legacy staff password 21"), "STAFF", true, Instant.now(), Set.of()));
        assertFalse(service.current("legacy.staff").recoveryPasscodeConfigured());

        var identity = service.setInitialRecoveryPasscode("legacy.staff", new SetStaffRecoveryPasscodeInput(
            "Legacy staff password 21", STAFF_PASSCODE, STAFF_PASSCODE));
        assertTrue(identity.recoveryPasscodeConfigured());
        assertNotEquals(STAFF_PASSCODE, accounts.findById(legacy.getId()).orElseThrow().getRecoveryPasscodeHash());
        assertThrows(ResponseStatusException.class, () -> service.setInitialRecoveryPasscode("legacy.staff",
            new SetStaffRecoveryPasscodeInput("Legacy staff password 21", "Another passcode 29", "Another passcode 29")));
    }

    @Test void staffCanRecoverUsernameAndResetPasswordWithOneTimeRecoveryToken() {
        service.createStaff(registration("Joshua Barista", "joshua", STAFF_PASSWORD, STAFF_PASSCODE));
        assertEquals("joshua", service.recoverStaffUsername(" Joshua   Barista ", STAFF_PASSCODE));
        assertThrows(ResponseStatusException.class, () -> service.recoverStaffUsername("Joshua Barista", "wrong code"));

        String token = service.verifyStaffRecovery("joshua", STAFF_PASSCODE);
        entityManager.flush();
        entityManager.clear();
        service = new WorkspaceAccountService(accounts, encoder, new SessionRegistryImpl());
        service.resetStaffPassword(token, "New secure staff password 23", "New secure staff password 23");
        var updated = accounts.findByUsernameKey("joshua").orElseThrow();
        assertTrue(encoder.matches("New secure staff password 23", updated.getPasswordHash()));
        assertFalse(encoder.matches(STAFF_PASSWORD, updated.getPasswordHash()));
        assertEquals(null, updated.getPasswordRecoveryTokenHash());
        assertThrows(ResponseStatusException.class,
            () -> service.resetStaffPassword(token, "Another secure password 24", "Another secure password 24"));
    }

    @Test void loginAuthoritiesGiveStaffOnlyDefaultsAndExplicitRestrictedGrants() {
        var staff = service.createStaff(registration("Barista One", "barista.one", STAFF_PASSWORD, STAFF_PASSCODE));
        service.setStaffPermissions(staff.id(), Set.of("ORDERS"));
        var staffUser = new WorkspaceAccountDetailsService(accounts).loadUserByUsername("barista.one");
        Set<String> authorities = staffUser.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(java.util.stream.Collectors.toSet());
        assertTrue(authorities.containsAll(Set.of("ROLE_STAFF", "PERM_ACCOUNT", "PERM_DASHBOARD", "PERM_HISTORY",
            "PERM_REPORTS", "PERM_CUSTOMERS", "PERM_ORDERS")));
        assertFalse(authorities.contains("PERM_PRODUCTS"));
        assertFalse(authorities.contains("PERM_SETTINGS"));

        accounts.saveAndFlush(new WorkspaceAccount("Mark", "mark", encoder.encode("Existing owner password 19"),
            "OWNER", true, Instant.now(), Set.copyOf(WorkspacePermissions.ALL)));
        var owner = new WorkspaceAccountDetailsService(accounts).loadUserByUsername("mark");
        Set<String> ownerAuthorities = owner.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(java.util.stream.Collectors.toSet());
        assertTrue(ownerAuthorities.contains("ROLE_OWNER"));
        WorkspacePermissions.ALL.forEach(permission -> assertTrue(ownerAuthorities.contains("PERM_" + permission)));
        assertFalse(ownerAuthorities.contains("PERM_ACCOUNT"));
    }

    @Test void staffCanChangeOnlyTheirOwnVerifiedCredentialsAndPermissionsCanBeRevoked() {
        var staff = service.createStaff(registration("Barista One", "barista.one", STAFF_PASSWORD, STAFF_PASSCODE));
        service.setStaffPermissions(staff.id(), Set.of("ORDERS", "PRODUCTS"));
        assertTrue(service.current("barista.one").permissions().containsAll(Set.of("DASHBOARD", "HISTORY", "REPORTS", "CUSTOMERS", "ORDERS", "PRODUCTS")));
        assertFalse(service.current("barista.one").permissions().contains("INVENTORY"));
        service.setStaffPermissions(staff.id(), Set.of());
        assertEquals(Set.of("DASHBOARD", "HISTORY", "REPORTS", "CUSTOMERS", "ACCOUNT"),
            Set.copyOf(service.current("barista.one").permissions()));

        service.changeUsername("barista.one", new ChangeUsernameInput(STAFF_PASSWORD, "barista.new"));
        service.changePassword("barista.new", new ChangePasswordInput(STAFF_PASSWORD,
            "New secure staff password 23", "New secure staff password 23"));
        entityManager.flush();
        entityManager.clear();

        var updated = accounts.findByUsernameKey("barista.new").orElseThrow();
        assertTrue(encoder.matches("New secure staff password 23", updated.getPasswordHash()));
        assertTrue(encoder.matches(STAFF_PASSCODE, updated.getRecoveryPasscodeHash()));
        assertFalse(accounts.findByUsernameKey("barista.one").isPresent());
    }
}
