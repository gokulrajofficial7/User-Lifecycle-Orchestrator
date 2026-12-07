package com.ulo.features;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.grants.RevocationOperationStatus;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ProvisioningService;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "ulo.connectors.simulated-mode=true")
@AutoConfigureMockMvc
@ActiveProfiles("local")
class AccessLifecyclePhase3Test {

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
    private ProvisioningService provisioningService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User ensureUser(String email, String name, Role role) {
        return userRepository.findByEmailIgnoreCase(email).orElseGet(() -> {
            User u = new User();
            u.setEmail(email);
            u.setName(name);
            u.setRole(role);
            u.setActive(true);
            u.setPasswordHash(passwordEncoder.encode("Phase3Pass@123"));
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

    private String login(String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Phase3Pass@123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void directGrantRespectsScopeDuplicateGuardAndOutboxExecutionAndRevocation() throws Exception {
        ensureUser("p3-hr@technova.example", "P3 HR", Role.HR_ADMIN);
        User mgrA = ensureUser("p3-mgrA@technova.example", "P3 Mgr A", Role.MANAGER);
        ensureUser("p3-mgrB@technova.example", "P3 Mgr B", Role.MANAGER);
        User empUser = ensureUser("p3-emp1@technova.example", "P3 Emp 1", Role.EMPLOYEE);
        Employee emp = ensureEmployee("P3-EMP-1", "P3 Emp 1", "p3-emp1@technova.example", mgrA, empUser.getId());

        String hrToken = login("p3-hr@technova.example");
        String mgrAToken = login("p3-mgrA@technova.example");
        String mgrBToken = login("p3-mgrB@technova.example");
        String empToken = login("p3-emp1@technova.example");

        // Catalog endpoints work for authorized roles and block employee on admin catalog
        mockMvc.perform(get("/api/v1/employee-portal/catalog").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/grants/catalog").header("Authorization", "Bearer " + hrToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/grants/catalog").header("Authorization", "Bearer " + empToken))
                .andExpect(status().isForbidden());

        // EMPLOYEE cannot invoke direct grant
        mockMvc.perform(post("/api/v1/grants")
                        .header("Authorization", "Bearer " + empToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeId\":" + emp.getId() + ",\"targetSystem\":\"GITHUB\",\"entitlementKey\":\"p3-core\",\"reason\":\"Self grant\"}"))
                .andExpect(status().isForbidden());

        // Cross-scope MANAGER cannot grant
        mockMvc.perform(post("/api/v1/grants")
                        .header("Authorization", "Bearer " + mgrBToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeId\":" + emp.getId() + ",\"targetSystem\":\"GITHUB\",\"entitlementKey\":\"p3-core\",\"reason\":\"Cross scope\"}"))
                .andExpect(status().isForbidden());

        // Authorized MANAGER directly grants GITHUB p3-core
        mockMvc.perform(post("/api/v1/grants")
                        .header("Authorization", "Bearer " + mgrAToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeId\":" + emp.getId() + ",\"targetSystem\":\"GITHUB\",\"entitlementKey\":\"p3-core\",\"reason\":\"Project onboarding\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("QUEUED"));

        // Duplicate direct grant is rejected (409)
        mockMvc.perform(post("/api/v1/grants")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"employeeId\":" + emp.getId() + ",\"targetSystem\":\"GITHUB\",\"entitlementKey\":\"p3-core\",\"reason\":\"Duplicate\"}"))
                .andExpect(status().isConflict());

        // Run outbox -> grant becomes ACTIVE
        provisioningService.runDueTasks(20, "p3-worker");
        AccessGrant activeGrant = accessGrantRepository
                .findFirstByEmployeeIdAndTargetSystemAndEntitlementKeyAndStatusIn(
                        emp.getId(), PolicyApp.GITHUB, "p3-core", java.util.List.of(AccessGrantStatus.ACTIVE))
                .orElseThrow();

        // HR_ADMIN revokes -> QUEUED -> runDueTasks -> REVOKED & COMPLETED
        mockMvc.perform(post("/api/v1/grants/" + activeGrant.getId() + "/revoke")
                        .header("Authorization", "Bearer " + hrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Project ended\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revocationStatus").value("QUEUED"));

        provisioningService.runDueTasks(20, "p3-worker");
        AccessGrant revokedGrant = accessGrantRepository.findById(activeGrant.getId()).orElseThrow();
        assertThat(revokedGrant.getStatus()).isEqualTo(AccessGrantStatus.REVOKED);
        assertThat(revokedGrant.getRevocationStatus()).isEqualTo(RevocationOperationStatus.COMPLETED);
        assertThat(revokedGrant.getRevokedAt()).isNotNull();
    }

    @Test
    void pendingUserGrantRevocationCompletesCleanlyThroughOutbox() throws Exception {
        User mgr = ensureUser("p3-mgr2@technova.example", "P3 Mgr 2", Role.MANAGER);
        User empUser = ensureUser("p3-emp2@technova.example", "P3 Emp 2", Role.EMPLOYEE);
        Employee emp = ensureEmployee("P3-EMP-2", "P3 Emp 2", "p3-emp2@technova.example", mgr, empUser.getId());

        AccessGrant pendingUserGrant = new AccessGrant();
        pendingUserGrant.setEmployee(emp);
        pendingUserGrant.setTargetSystem(PolicyApp.DISCORD);
        pendingUserGrant.setEntitlementKey("p3-pending-role");
        pendingUserGrant.setStatus(AccessGrantStatus.PENDING_USER);
        pendingUserGrant.setGrantedAt(Instant.now());
        pendingUserGrant = accessGrantRepository.save(pendingUserGrant);

        String mgrToken = login("p3-mgr2@technova.example");
        mockMvc.perform(post("/api/v1/grants/" + pendingUserGrant.getId() + "/revoke")
                        .header("Authorization", "Bearer " + mgrToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Invitation no longer needed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revocationStatus").value("QUEUED"));

        provisioningService.runDueTasks(20, "p3-worker");
        AccessGrant updated = accessGrantRepository.findById(pendingUserGrant.getId()).orElseThrow();
        assertThat(updated.getStatus()).isEqualTo(AccessGrantStatus.REVOKED);
        assertThat(updated.getRevocationStatus()).isEqualTo(RevocationOperationStatus.COMPLETED);
    }
}
