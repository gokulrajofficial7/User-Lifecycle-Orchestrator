package com.ulo.features;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.auth.TokenRevocationService;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.policies.PolicyApp;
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

import java.time.Instant;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class EmployeePortalTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private AccessGrantRepository accessGrantRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenRevocationService tokenRevocationService;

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

    private Employee ensureEmployee(String code, String name, String email, User manager, Long userId) {
        return employeeRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            Employee e = new Employee();
            e.setEmployeeCode(code);
            e.setName(name);
            e.setEmail(email);
            e.setDepartment("Engineering");
            e.setJobRole("Software Engineer");
            e.setEmploymentType(EmploymentType.FULL_TIME);
            e.setLocation("Bengaluru");
            e.setStatus(EmployeeStatus.PROVISIONED);
            e.setManager(manager);
            e.setUserId(userId);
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
    void employeeCanAccessSelfPortalAndIsBlockedFromHrAndManagerApis() throws Exception {
        User manager = ensureUser("emp-portal-mgr@technova.example", "Portal Mgr", Role.MANAGER, "TestPass@123");
        User hr = ensureUser("emp-portal-hr@technova.example", "Portal HR", Role.HR_ADMIN, "TestPass@123");
        User empUser = ensureUser("emp-portal-me@technova.example", "Meera Portal", Role.EMPLOYEE, "TestPass@123");
        User otherEmpUser = ensureUser("emp-portal-other@technova.example", "Other Portal", Role.EMPLOYEE, "TestPass@123");

        Employee me = ensureEmployee("EMP-PORTAL-1", "Meera Portal", "emp-portal-me@technova.example", manager, empUser.getId());
        Employee other = ensureEmployee("EMP-PORTAL-2", "Other Portal", "emp-portal-other@technova.example", manager, otherEmpUser.getId());

        if (accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(me.getId()).isEmpty()) {
            AccessGrant grant = new AccessGrant();
            grant.setEmployee(me);
            grant.setTargetSystem(PolicyApp.GITHUB);
            grant.setEntitlementKey("eng-core");
            grant.setStatus(AccessGrantStatus.ACTIVE);
            grant.setGrantedAt(Instant.now());
            accessGrantRepository.save(grant);
        }
        if (accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(other.getId()).isEmpty()) {
            AccessGrant otherGrant = new AccessGrant();
            otherGrant.setEmployee(other);
            otherGrant.setTargetSystem(PolicyApp.DISCORD);
            otherGrant.setEntitlementKey("other-secret-role");
            otherGrant.setStatus(AccessGrantStatus.ACTIVE);
            otherGrant.setGrantedAt(Instant.now());
            accessGrantRepository.save(otherGrant);
        }

        String empToken = loginAndGetToken("emp-portal-me@technova.example", "TestPass@123");
        String mgrToken = loginAndGetToken("emp-portal-mgr@technova.example", "TestPass@123");
        String hrToken = loginAndGetToken("emp-portal-hr@technova.example", "TestPass@123");

        // Self-only endpoints succeed
        mockMvc.perform(get("/api/v1/employee-portal/me")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("emp-portal-me@technova.example"));

        mockMvc.perform(get("/api/v1/employee-portal/access")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].entitlementKey").value("eng-core"))
                .andExpect(jsonPath("$.length()").value(1));

        // Submit access request -> created as PENDING, never self-approved
        mockMvc.perform(post("/api/v1/employee-portal/requests")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetSystem\":\"GITHUB\",\"entitlementKey\":\"platform-docs\",\"reason\":\"Need docs repo access\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.employeeId").value(me.getId()));

        mockMvc.perform(get("/api/v1/employee-portal/activity")
                        .header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kind").value("ACCESS_REQUEST"));

        // EMPLOYEE is blocked (403) from HR/Manager endpoints
        mockMvc.perform(get("/api/v1/employees").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/approvals").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/audit/logs").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/reports/summary").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/policies").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/search?q=Meera").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());

        // HR_ADMIN and MANAGER cannot access /api/v1/employee-portal/*
        mockMvc.perform(get("/api/v1/employee-portal/me").header("Authorization", "Bearer " + mgrToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/employee-portal/me").header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void userLevelTokenRevocationInvalidatesPriorJwts() throws Exception {
        User user = ensureUser("revoke-check@technova.example", "Revoke Check", Role.EMPLOYEE, "TestPass@123");
        ensureEmployee("EMP-REVOKE-1", "Revoke Check", "revoke-check@technova.example", null, user.getId());
        String token = loginAndGetToken("revoke-check@technova.example", "TestPass@123");

        mockMvc.perform(get("/api/v1/employee-portal/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        tokenRevocationService.revokeAllForUser(user.getId());

        mockMvc.perform(get("/api/v1/employee-portal/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
}
