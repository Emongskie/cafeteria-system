package ph.kapengbarako.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

@SpringBootTest(properties = {
    "spring.session.jdbc.initialize-schema=always",
    "spring.datasource.url=jdbc:h2:mem:jdbc-session-persistence;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "app.security.username=test-owner",
    "app.security.password=test-owner-password"
})
class JdbcSessionPersistenceTest {
    @Autowired
    private SessionRepository<? extends Session> sessions;

    @Test
    void sessionAttributesCanBeLoadedAgainFromTheDatabase() {
        verifyPersistedSession(sessions);
    }

    private static <S extends Session> void verifyPersistedSession(SessionRepository<S> repository) {
        S created = repository.createSession();
        created.setAttribute("workspace.marker", "persisted-session");
        repository.save(created);

        S loaded = repository.findById(created.getId());
        assertNotNull(loaded);
        assertEquals("persisted-session", loaded.getAttribute("workspace.marker"));
    }
}
