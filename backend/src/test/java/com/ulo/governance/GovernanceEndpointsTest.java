package com.ulo.governance;

import com.ulo.connectors.ConnectorProperties;
import com.ulo.connectors.ConnectorRouter;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningTask;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ulo.auth.UserPrincipal;
import com.ulo.users.Role;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "app.demo.seed-enabled=true",
        "app.demo.admin-password=DemoAdminTestPassword123!",
        "app.demo.manager-password=DemoManagerTestPassword123!",
        "ulo.connectors.simulated-mode=true"
})
@Transactional
class GovernanceEndpointsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ConnectorRouter connectorRouter;

    @Autowired
    private ConnectorProperties connectorProperties;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private AccessGrantRepository accessGrantRepository;

    private UsernamePasswordAuthenticationToken auth(Long id, String email, Role role) {
        UserPrincipal principal = new UserPrincipal(id, email, "Test " + role.name(), role);
        return new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))
        );
    }

    @Test
    void workflowsAndReportsReturnDatabaseBackedDataAndRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/workflows")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/reports/summary")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/residue")).andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/workflows")
                        .with(authentication(auth(1L, "hr.admin@technova.example", Role.HR_ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].employeeName").exists());

        mockMvc.perform(get("/api/v1/reports/summary")
                        .with(authentication(auth(1L, "hr.admin@technova.example", Role.HR_ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalEmployees").isNumber())
                .andExpect(jsonPath("$.connectorsSimulated").value(4));
    }

    @Test
    void residueScanDetectsUnrevokedGrantOnRevokedEmployeeAndEnforcesHrAdminOnly() throws Exception {
        Employee revoked = new Employee();
        revoked.setEmployeeCode("TN-RES-1");
        revoked.setName("Residue Subject");
        revoked.setEmail("residue.subject@technova.example");
        revoked.setDepartment("Engineering");
        revoked.setJobRole("Software Engineer");
        revoked.setEmploymentType(EmploymentType.FULL_TIME);
        revoked.setLocation("Bengaluru");
        revoked.setStatus(EmployeeStatus.REVOKED);
        revoked.setEndDate(LocalDate.now().minusDays(2));
        revoked = employeeRepository.save(revoked);

        AccessGrant grant = new AccessGrant();
        grant.setEmployee(revoked);
        grant.setTargetSystem(PolicyApp.GITHUB);
        grant.setEntitlementKey("eng-core");
        grant.setExternalAccountId("DEMO-SIMULATED:gh-res-1");
        grant.setStatus(AccessGrantStatus.ACTIVE);
        grant.setGrantedAt(Instant.now());
        accessGrantRepository.save(grant);

        // MANAGER cannot run residue scan
        mockMvc.perform(post("/api/v1/residue/scan")
                        .with(authentication(auth(2L, "manager@technova.example", Role.MANAGER))))
                .andExpect(status().isForbidden());

        // HR_ADMIN scan detects the real orphaned active grant
        mockMvc.perform(post("/api/v1/residue/scan")
                        .with(authentication(auth(1L, "hr.admin@technova.example", Role.HR_ADMIN))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].employeeName").value("Residue Subject"))
                .andExpect(jsonPath("$[0].status").value("OPEN"));
    }

    @Test
    void connectorRouterUsesExplicitSimulatedModeWhenUnconfigured() {
        assertThat(connectorProperties.isSimulatedMode()).isTrue();
        Employee emp = employeeRepository.findByEmailIgnoreCase("arun.kumar@technova.example").orElseThrow();
        ProvisioningTask task = new ProvisioningTask();
        task.setEmployee(emp);
        task.setTargetSystem(PolicyApp.GITHUB);
        task.setOperation(PolicyActionType.ADD_TO_TEAM);
        task.setEntitlementKey("eng-core");

        ConnectorOutcome outcome = connectorRouter.execute(task, emp);
        assertThat(outcome.success()).isTrue();
        assertThat(outcome.externalAccountId()).startsWith("DEMO-SIMULATED:github-");
    }
}
