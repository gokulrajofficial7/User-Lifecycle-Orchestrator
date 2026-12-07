package com.ulo.demo;

import com.ulo.audit.AuditLogResponse;
import com.ulo.audit.AuditService;
import com.ulo.common.dto.PagedResponse;
import com.ulo.employees.EmployeeRepository;
import com.ulo.policies.PolicyRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@TestPropertySource(properties = {
        "app.demo.seed-enabled=true",
        "app.demo.admin-password=DemoAdminTestPassword123!",
        "app.demo.manager-password=DemoManagerTestPassword123!"
})
@Transactional
class DemoDataSeederTest {

    @Autowired
    private DemoDataSeeder demoDataSeeder;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PolicyRepository policyRepository;

    @Autowired
    private AuditService auditService;

    @Test
    void seedsTechNovaDemoDataIdempotentlyAndMaintainsValidAuditChain() {
        long employeesBefore = employeeRepository.count();
        assertThat(employeesBefore).isGreaterThanOrEqualTo(20);
        assertThat(employeeRepository.findByEmailIgnoreCase("arun.kumar@technova.example")).isPresent();
        assertThat(employeeRepository.findByEmailIgnoreCase("divya.s@technova.example")).isPresent();
        assertThat(employeeRepository.findByEmailIgnoreCase("rahul.kumar@technova.example")).isPresent();
        assertThat(policyRepository.count()).isGreaterThanOrEqualTo(5);

        // Second execution must insert 0 duplicate records
        DemoSeedReport secondRun = demoDataSeeder.seedDemoData();
        assertThat(secondRun.inserted()).isZero();
        assertThat(employeeRepository.count()).isEqualTo(employeesBefore);

        // Audit hash chain must remain valid
        assertThat(auditService.verifyChain().valid()).isTrue();

        // Audit listing must return persisted entries
        PagedResponse<AuditLogResponse> logs = auditService.listLogs(null, null, PageRequest.of(0, 20));
        assertThat(logs.totalElements()).isGreaterThan(0);
    }
}
