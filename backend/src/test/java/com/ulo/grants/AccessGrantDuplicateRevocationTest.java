package com.ulo.grants;

import com.ulo.audit.AuditLogRepository;
import com.ulo.auth.UserPrincipal;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("local")
class AccessGrantDuplicateRevocationTest {

    @Autowired private AccessGrantService accessGrantService;
    @Autowired private AccessGrantRepository grantRepository;
    @Autowired private ProvisioningTaskRepository taskRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void repeatedRemovalRequestsReuseExistingTaskWithoutCreatingDuplicates() {
        User admin = saveUser("dup.hr." + System.nanoTime() + "@technova.dev", Role.HR_ADMIN);
        User mgr = saveUser("dup.mgr." + System.nanoTime() + "@technova.dev", Role.MANAGER);

        Employee emp = new Employee();
        emp.setName("Arun Kumar");
        emp.setEmail("dup.emp." + System.nanoTime() + "@technova.dev");
        emp.setDepartment("Engineering");
        emp.setJobRole("Software Engineer");
        emp.setEmploymentType(EmploymentType.FULL_TIME);
        emp.setLocation("Bengaluru");
        emp.setManager(mgr);
        emp.setStatus(EmployeeStatus.PROVISIONED);
        emp.setAccountSecurityStatus(AccountSecurityStatus.ACTIVE);
        emp = employeeRepository.save(emp);

        AccessGrant grant = new AccessGrant();
        grant.setEmployee(emp);
        grant.setTargetSystem(PolicyApp.GITHUB);
        grant.setEntitlementKey("eng-core");
        grant.setStatus(AccessGrantStatus.ACTIVE);
        grant.setGrantedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        grant = grantRepository.save(grant);

        UserPrincipal hrPrincipal = new UserPrincipal(admin.getId(), admin.getEmail(), admin.getName(), Role.HR_ADMIN);
        UserPrincipal mgrPrincipal = new UserPrincipal(mgr.getId(), mgr.getEmail(), mgr.getName(), Role.MANAGER);

        AccessGrantResponse first = accessGrantService.initiateGrantRevocation(
                grant.getId(), RevocationInitiatorType.HR_ADMIN_INITIATED_REVOCATION, hrPrincipal, "Project ended"
        );
        AccessGrantResponse second = accessGrantService.initiateGrantRevocation(
                grant.getId(), RevocationInitiatorType.MANAGER_INITIATED_REVOCATION, mgrPrincipal, "Duplicate click"
        );

        assertThat(first.revocationTaskId()).isNotNull();
        assertThat(second.revocationTaskId()).isEqualTo(first.revocationTaskId());
        assertThat(taskRepository.findAll().stream()
                .filter(t -> t.getId().equals(first.revocationTaskId()))
                .count()).isEqualTo(1L);
        assertThat(auditLogRepository.findAll()).anyMatch(a -> "ACCESS_REVOCATION_DUPLICATE_IGNORED".equals(a.getAction()));
    }

    private User saveUser(String email, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setName("Tester");
        u.setRole(role);
        u.setPasswordHash(passwordEncoder.encode("Pass@12345"));
        u.setActive(true);
        return userRepository.save(u);
    }
}
