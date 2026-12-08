package com.karan.studysessiontracker;

import com.jayway.jsonpath.JsonPath;
import com.karan.studysessiontracker.entity.AccountStatus;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.SubjectRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.RefreshCookies;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The role rules, exercised through HTTP: user vs admin vs super admin. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminAccessIntegrationTest {

    private static final String PASSWORD = "correct-horse-battery";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SubjectRepository subjectRepository;

    @Test
    void normalUser_cannotReachAnyAdminEndpoint() throws Exception {
        String token = signUp("adm_user1", Role.USER).token;
        Long someId = userRepository.findByUsername("adm_user1").orElseThrow().getId();

        mockMvc.perform(auth(get("/api/admin/users"), token)).andExpect(status().isForbidden());
        mockMvc.perform(auth(get("/api/admin/stats"), token)).andExpect(status().isForbidden());
        mockMvc.perform(auth(get("/api/admin/audit"), token)).andExpect(status().isForbidden());
        mockMvc.perform(auth(delete("/api/admin/users/" + someId), token)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users")).andExpect(status().isUnauthorized());
    }

    @Test
    void admin_canListAndSuspendUsers_butCannotChangeRolesDeleteOrTouchAdmins() throws Exception {
        String adminToken = signUp("adm_admin1", Role.ADMIN).token;
        Session target = signUp("adm_target1", Role.USER);
        Long targetId = idOf("adm_target1");
        Long otherAdminId = userRepository.save(newUser("adm_admin2", Role.ADMIN)).getId();
        Long superAdminId = userRepository.save(newUser("adm_owner1", Role.SUPER_ADMIN)).getId();

        mockMvc.perform(auth(get("/api/admin/users").param("q", "adm_target1"), adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].username").value("adm_target1"))
                .andExpect(jsonPath("$.content[0].manageable").value(true));
        mockMvc.perform(auth(get("/api/admin/stats"), adminToken)).andExpect(status().isOk());

        // Suspending signs the target out at once: access token and refresh token both stop working.
        mockMvc.perform(auth(patch("/api/admin/users/" + targetId + "/status"), adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        mockMvc.perform(auth(get("/api/account/me"), target.token)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh").cookie(target.cookie)).andExpect(status().isUnauthorized());

        mockMvc.perform(auth(patch("/api/admin/users/" + targetId + "/status"), adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk());

        // Role changes and deletion belong to the super admin only.
        mockMvc.perform(auth(patch("/api/admin/users/" + targetId + "/role"), adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(auth(delete("/api/admin/users/" + targetId), adminToken)).andExpect(status().isForbidden());

        // An admin cannot act on another admin, on the super admin, or on themselves.
        for (Long id : new Long[]{otherAdminId, superAdminId, idOf("adm_admin1")}) {
            mockMvc.perform(auth(patch("/api/admin/users/" + id + "/status"), adminToken)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SUSPENDED\"}"))
                    .andExpect(status().isForbidden());
        }
        assertEquals(AccountStatus.ACTIVE, userRepository.findById(superAdminId).orElseThrow().getStatus());
    }

    @Test
    void superAdmin_canPromoteDemoteAndDelete_butNobodyCanChangeASuperAdmin() throws Exception {
        String ownerToken = signUp("adm_owner2", Role.SUPER_ADMIN).token;
        Session member = signUp("adm_member1", Role.USER);
        Long memberId = idOf("adm_member1");
        Long ownerId = idOf("adm_owner2");

        mockMvc.perform(auth(patch("/api/admin/users/" + memberId + "/role"), ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"ADMIN\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        // The promotion applies to the member's existing token on the very next request.
        mockMvc.perform(auth(get("/api/admin/stats"), member.token)).andExpect(status().isOk());

        mockMvc.perform(auth(patch("/api/admin/users/" + memberId + "/role"), ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"SUPER_ADMIN\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(auth(patch("/api/admin/users/" + ownerId + "/role"), ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(auth(delete("/api/admin/users/" + ownerId), ownerToken)).andExpect(status().isForbidden());

        mockMvc.perform(auth(patch("/api/admin/users/" + memberId + "/role"), ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"USER\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(auth(get("/api/admin/stats"), member.token)).andExpect(status().isForbidden());

        // Deleting removes the account together with what it owns.
        mockMvc.perform(auth(post("/api/subjects"), member.token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Maths\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(auth(delete("/api/admin/users/" + memberId), ownerToken)).andExpect(status().isNoContent());

        assertFalse(userRepository.findById(memberId).isPresent());
        assertEquals(0, subjectRepository.findAll().stream().filter(s -> s.getUser().getId().equals(memberId)).count());
        mockMvc.perform(auth(get("/api/account/me"), member.token)).andExpect(status().isUnauthorized());

        mockMvc.perform(auth(get("/api/admin/audit"), ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].action").value("USER_DELETED"));
    }

    private record Session(String token, Cookie cookie) {
    }

    /** Registers through the API, then sets the role directly, the way the bootstrap or a super admin would. */
    private Session signUp(String username, Role role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"email\":\"" + username
                                + "@example.com\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();

        if (role != Role.USER) {
            User user = userRepository.findByUsername(username).orElseThrow();
            user.setRole(role);
            userRepository.save(user);
        }
        return new Session(JsonPath.read(result.getResponse().getContentAsString(), "$.token"),
                result.getResponse().getCookie(RefreshCookies.NAME));
    }

    private static User newUser(String username, Role role) {
        return new User(null, username, null, role);
    }

    private Long idOf(String username) {
        return userRepository.findByUsername(username).orElseThrow().getId();
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header("Authorization", "Bearer " + token);
    }
}
