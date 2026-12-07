package ph.kapengbarako.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import ph.kapengbarako.dto.ApiDtos.CreateStaffAccountInput;
import ph.kapengbarako.dto.ApiDtos.ChangePasswordInput;
import ph.kapengbarako.dto.ApiDtos.ChangeUsernameInput;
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
    @Autowired TestEntityManager entityManager;
    @Autowired WorkspaceAccountRepository accounts;
    private BCryptPasswordEncoder encoder;
    private WorkspaceAccountService service;

    @BeforeEach void setUp() {
        encoder = new BCryptPasswordEncoder();
        service = new WorkspaceAccountService(accounts, encoder, new SessionRegistryImpl());
    }

    @Test void staffCredentialsAreHashedAndPermissionsPersistAcrossReload() {
        var created = service.createStaff(new CreateStaffAccountInput("barista.one",
            "A secure sample password 19", "A secure sample password 19", Set.of("ORDERS", "HISTORY")));
        entityManager.flush();
        entityManager.clear();

        var persisted = accounts.findById(created.id()).orElseThrow();
        assertEquals("STAFF", persisted.getRole());
        assertTrue(persisted.isEnabled());
        assertNotEquals("A secure sample password 19", persisted.getPasswordHash());
        assertTrue(encoder.matches("A secure sample password 19", persisted.getPasswordHash()));
        assertEquals(Set.of("ORDERS", "HISTORY"), persisted.getPermissions());
        assertEquals("barista.one", accounts.findByUsernameKey("barista.one").orElseThrow().getUsername());
    }

    @Test void duplicateUsernamesAndUnapprovedAdministratorPermissionsAreRejected() {
        service.createStaff(new CreateStaffAccountInput("barista.one",
            "A secure sample password 19", "A secure sample password 19", Set.of("ORDERS")));

        assertThrows(ResponseStatusException.class, () -> service.createStaff(new CreateStaffAccountInput("BARISTA.ONE",
            "A secure sample password 20", "A secure sample password 20", Set.of("ORDERS"))));
        assertThrows(ResponseStatusException.class, () -> service.createStaff(new CreateStaffAccountInput("barista.two",
            "A secure sample password 20", "A secure sample password 20", Set.of("OWNER"))));
        assertFalse(accounts.findByUsernameKey("barista.two").isPresent());
    }

    @Test void firstOwnerEnvironmentCredentialsAreSeededAsABcryptHash() {
        new WorkspaceAccountBootstrap(accounts, encoder, "CoffeeOwner",
            "Initial owner password 19").run(new DefaultApplicationArguments());
        entityManager.flush();
        entityManager.clear();

        var owner = accounts.findByUsernameKey("coffeeowner").orElseThrow();
        assertEquals("OWNER", owner.getRole());
        assertTrue(encoder.matches("Initial owner password 19", owner.getPasswordHash()));
        assertNotEquals("Initial owner password 19", owner.getPasswordHash());
        assertEquals(Set.copyOf(WorkspacePermissions.ALL), owner.getPermissions());
    }

    @Test void laterDeploymentDoesNotReplaceTheSavedOwnerCredentials() {
        String existingHash = encoder.encode("Existing owner password 19");
        accounts.saveAndFlush(new WorkspaceAccount("coffeeowner", "coffeeowner", existingHash,
            "OWNER", true, java.time.Instant.now(), Set.copyOf(WorkspacePermissions.ALL)));

        new WorkspaceAccountBootstrap(accounts, encoder, "coffeeowner",
            "Changed environment password 20").run(new DefaultApplicationArguments());
        entityManager.flush();
        entityManager.clear();

        var owner = accounts.findByUsernameKey("coffeeowner").orElseThrow();
        assertEquals(existingHash, owner.getPasswordHash());
        assertTrue(encoder.matches("Existing owner password 19", owner.getPasswordHash()));
        assertFalse(encoder.matches("Changed environment password 20", owner.getPasswordHash()));
        assertEquals(1, accounts.count());
    }

    @Test void ownerCanUpdateStaffPermissionsAndDeactivateTheAccount() {
        var staff = service.createStaff(new CreateStaffAccountInput("barista.one",
            "A secure sample password 19", "A secure sample password 19", Set.of("ORDERS")));

        service.setStaffPermissions(staff.id(), Set.of("HISTORY", "CUSTOMERS"));
        service.setStaffEnabled(staff.id(), false);
        entityManager.flush();
        entityManager.clear();

        var updated = accounts.findById(staff.id()).orElseThrow();
        assertFalse(updated.isEnabled());
        assertEquals(Set.of("HISTORY", "CUSTOMERS"), updated.getPermissions());
    }

    @Test void aUserCanChangeOnlyTheirOwnVerifiedCredentials() {
        accounts.saveAndFlush(new WorkspaceAccount("coffeeowner", "coffeeowner",
            encoder.encode("Existing owner password 19"), "OWNER", true, java.time.Instant.now(),
            Set.copyOf(WorkspacePermissions.ALL)));

        service.changeUsername("coffeeowner", new ChangeUsernameInput("Existing owner password 19", "new.owner"));
        service.changePassword("new.owner", new ChangePasswordInput("Existing owner password 19",
            "New secure owner password 20", "New secure owner password 20"));
        entityManager.flush();
        entityManager.clear();

        var updated = accounts.findByUsernameKey("new.owner").orElseThrow();
        assertEquals("new.owner", updated.getUsernameKey());
        assertTrue(encoder.matches("New secure owner password 20", updated.getPasswordHash()));
        assertFalse(encoder.matches("Existing owner password 19", updated.getPasswordHash()));
        assertFalse(accounts.findByUsernameKey("coffeeowner").isPresent());
    }

    @Test void ownerCanRecoverTheSavedUsernameUsingTheCurrentPassword() {
        accounts.saveAndFlush(new WorkspaceAccount("Mark_De_Salsala", "mark_de_salsala",
            encoder.encode("Existing owner password 19"), "OWNER", true, java.time.Instant.now(),
            Set.copyOf(WorkspacePermissions.ALL)));

        assertEquals("Mark_De_Salsala", service.recoverOwnerUsername("Existing owner password 19"));
        assertThrows(ResponseStatusException.class, () -> service.recoverOwnerUsername("Wrong password 20"));
    }
}
