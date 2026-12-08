package ph.kapengbarako.security;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import jakarta.servlet.http.Cookie;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {
    "spring.datasource.url=jdbc:h2:mem:workspace-security;MODE=MySQL;DB_CLOSE_DELAY=-1",
    "spring.datasource.driver-class-name=org.h2.Driver",
    "spring.datasource.username=sa",
    "spring.datasource.password=",
    "spring.jpa.hibernate.ddl-auto=create-drop",
    "app.security.username=Mark",
    "app.security.password=Initial owner password 19"
})
@AutoConfigureMockMvc
class WorkspaceAuthorizationIntegrationTest {
    private static final String STAFF_PASSWORD = "A secure sample password 19";
    @Autowired MockMvc mvc;

    @Test void staffDefaultsAndOwnerOnlyApiPermissionsAreEnforcedBySecurityFilterChain() throws Exception {
        mvc.perform(get("/api/orders")).andExpect(status().isUnauthorized());
        String registration = """
            {"fullName":"Joshua Barista","username":"joshua.barista","password":"A secure sample password 19",
             "confirmPassword":"A secure sample password 19","recoveryPasscode":"Safe recovery code 29",
             "confirmRecoveryPasscode":"Safe recovery code 29"}
            """;
        mvc.perform(post("/api/public/staff/register").with(csrf()).contentType("application/json").content(registration))
            .andExpect(status().isCreated());

        MvcResult login = mvc.perform(post("/login").with(csrf()).param("username", "joshua.barista")
                .param("password", STAFF_PASSWORD).param("workspaceRole", "STAFF"))
            .andExpect(status().is3xxRedirection()).andReturn();
        Cookie staffSession = sessionCookie(login);

        mvc.perform(get("/api/workspace/me").cookie(staffSession))
            .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("STAFF"))
            .andExpect(jsonPath("$.recoveryPasscodeConfigured").value(true));
        mvc.perform(get("/api/dashboard").cookie(staffSession))
            .andExpect(status().isOk()).andExpect(jsonPath("$.recentActivities").isEmpty())
            .andExpect(jsonPath("$.paymentBreakdown").isEmpty());
        mvc.perform(get("/api/order-history").cookie(staffSession)).andExpect(status().isOk());
        mvc.perform(get("/api/orders").cookie(staffSession)).andExpect(status().isForbidden());
        mvc.perform(get("/api/settings").cookie(staffSession)).andExpect(status().isForbidden());
        mvc.perform(get("/api/workspace/accounts").cookie(staffSession)).andExpect(status().isForbidden());

        MvcResult ownerLogin = mvc.perform(post("/login").with(csrf()).param("username", "Mark")
                .param("password", "Initial owner password 19").param("workspaceRole", "OWNER"))
            .andExpect(status().is3xxRedirection()).andReturn();
        Cookie ownerSession = sessionCookie(ownerLogin);
        mvc.perform(get("/api/settings").cookie(ownerSession)).andExpect(status().isOk());
        mvc.perform(get("/api/workspace/accounts").cookie(ownerSession)).andExpect(status().isOk());
    }

    private static Cookie sessionCookie(MvcResult result) {
        Cookie cookie = result.getResponse().getCookie("JSESSIONID");
        if (cookie == null) cookie = result.getResponse().getCookie("SESSION");
        assertNotNull(cookie);
        return cookie;
    }
}
