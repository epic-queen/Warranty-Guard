package com.warrantyguard;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Boots the whole application on in-memory H2 and exercises authentication + role rules over real HTTP-style calls. */
@SpringBootTest(properties = {"app.seed.enabled=false"})
@AutoConfigureMockMvc
@ActiveProfiles("h2")
class AuthFlowIntegrationTest {
    @Autowired MockMvc mvc;

    private String registerAndGetToken(String email) throws Exception {
        String body = "{\"fullName\":\"Test User\",\"email\":\"" + email + "\",\"password\":\"Passw0rd!\"}";
        String json = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int i = json.indexOf("\"token\":\"") + 9;
        return json.substring(i, json.indexOf('"', i));
    }

    @Test void protectedEndpointRejectsAnonymous() throws Exception {
        mvc.perform(get("/api/claims")).andExpect(status().isUnauthorized());
    }

    @Test void customerCanRegisterAndListOwnClaimsButNotUseStaffDashboard() throws Exception {
        String token = registerAndGetToken("cust1@example.com");
        assertTrue(token.length() > 20);
        mvc.perform(get("/api/claims").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mvc.perform(get("/api/dashboard").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());   // role-based access control
    }

    @Test void wrongPasswordIsRejected() throws Exception {
        registerAndGetToken("cust2@example.com");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"cust2@example.com\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test void invalidRegistrationReturnsFieldErrors() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("{\"fullName\":\"\",\"email\":\"not-an-email\",\"password\":\"123\"}"))
                .andExpect(status().isBadRequest());
    }
}
