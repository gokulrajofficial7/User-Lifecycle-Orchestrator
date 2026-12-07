package com.ulo.features;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class HrAdminAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ensureUser(String email, String name, Role role, String rawPassword) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setName(name);
            u.setRole(role);
            u.setActive(true);
            u.setPasswordHash(passwordEncoder.encode(rawPassword));
            return userRepository.save(u);
        });
    }

    private Employee ensureEmployee(String code, String name, String email, String location, User manager) {
        return employeeRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            Employee e = new Employee();
            e.setEmployeeCode(code);
            e.setName(name);
            e.setEmail(email);
            e.setDepartment("Engineering");
            e.setJobRole("Software Engineer");
            e.setEmploymentType(EmploymentType.FULL_TIME);
            e.setLocation(location);
            e.setStatus(EmployeeStatus.PROVISIONED);
            e.setManager(manager);
            return employeeRepository.save(e);
        });
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void unauthenticatedRequestsToHrApisReturn401() throws Exception {
        mockMvc.perform(get("/api/v1/employees")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/audit/logs")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/integrations")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/users/managers")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/policies")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/reports/summary")).andExpect(status().isUnauthorized());
    }

    @Test
    void managerIsRejectedFromHrOnlyEndpointsAndCannotBypassEmployeeScoping() throws Exception {
        User admin = ensureUser("hr.authz@ulo.test", "HR Authz", Role.HR_ADMIN, "HrPass123!");
        User mgrA = ensureUser("mgr.a@ulo.test", "Manager A", Role.MANAGER, "MgrPass123!");
        User mgrB = ensureUser("mgr.b@ulo.test", "Manager B", Role.MANAGER, "MgrPass123!");

        Employee empA = ensureEmployee("HRZ-101", "Alice TeamA", "alice.a@ulo.test", "Bengaluru", mgrA);
        Employee empB = ensureEmployee("HRZ-102", "Bob TeamB", "bob.b@ulo.test", "Hyderabad", mgrB);

        String adminToken = loginAndGetToken(admin.getEmail(), "HrPass123!");
        String mgrAToken = loginAndGetToken(mgrA.getEmail(), "MgrPass123!");

        // MANAGER rejected from HR-only endpoints
        mockMvc.perform(get("/api/v1/audit/logs").header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/audit/verify").header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/integrations").header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/integrations/GITHUB/test").header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/users/managers").header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/residue/scan").header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/provisioning/run-due").header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/policies")
                        .header("Authorization", "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Blocked Policy",
                                  "trigger": "JOINER",
                                  "actions": [
                                    { "app": "GITHUB", "type": "ADD_TO_TEAM", "params": { "teamSlug": "eng-core" } }
                                  ],
                                  "requiresApproval": true,
                                  "priority": 10
                                }
                                """))
                .andExpect(status().isForbidden());

        // MANAGER cannot bypass scoping via ?managerId= tampering or direct IDOR
        mockMvc.perform(get("/api/v1/employees")
                        .param("managerId", String.valueOf(mgrB.getId()))
                        .param("search", "Bob TeamB")
                        .header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0));

        mockMvc.perform(get("/api/v1/employees/" + empB.getId())
                        .header("Authorization", "Bearer " + mgrAToken))
                .andExpect(status().isForbidden());

        // HR_ADMIN sees org-wide employees, can filter by location/employeeCode/managerId, and receives no secrets
        mockMvc.perform(get("/api/v1/employees")
                        .param("search", "HRZ-102")
                        .param("location", "Hyderabad")
                        .param("managerId", String.valueOf(mgrB.getId()))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].email").value("bob.b@ulo.test"))
                .andExpect(jsonPath("$.content[0].employeeCode").value("HRZ-102"));

        // HR_ADMIN integrations response never leaks secrets
        MvcResult integRes = mockMvc.perform(get("/api/v1/integrations")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andReturn();
        String integBody = integRes.getResponse().getContentAsString();
        assertThat(integBody).doesNotContain("passwordHash", "jwtSecret", "MAIL_PASSWORD");

        // Audit logs remain append-only (no PUT/DELETE)
        mockMvc.perform(delete("/api/v1/audit/logs").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(put("/api/v1/audit/logs").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().is4xxClientError());

        // HR_ADMIN can access empA directly as well
        mockMvc.perform(get("/api/v1/employees/" + empA.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice.a@ulo.test"));
    }
}
