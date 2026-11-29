package com.ulo.employees;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.audit.AuditLogRepository;
import com.ulo.audit.AuditService;
import com.ulo.auth.JwtService;
import com.ulo.provisioning.ProvisioningTaskRefRepository;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;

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
class EmployeeControllerTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UserRepository userRepository;
    @Autowired private EmployeeRepository employeeRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private AuditService auditService;
    @Autowired private ProvisioningTaskRefRepository provisioningTaskRefRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    private User hrAdmin;
    private User managerA;
    private User managerB;
    private String adminToken;
    private String managerAToken;
    private String managerBToken;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM provisioning_tasks");
        jdbcTemplate.execute("DELETE FROM access_grants");
        jdbcTemplate.execute("DELETE FROM approval_requests");
        jdbcTemplate.execute("DELETE FROM residue_findings");
        employeeRepository.deleteAll();
        userRepository.deleteAll();

        hrAdmin = createUser("HR Admin", "hr@ulo.local", Role.HR_ADMIN);
        managerA = createUser("Manager A", "managera@ulo.local", Role.MANAGER);
        managerB = createUser("Manager B", "managerb@ulo.local", Role.MANAGER);

        adminToken = jwtService.generateToken(hrAdmin);
        managerAToken = jwtService.generateToken(managerA);
        managerBToken = jwtService.generateToken(managerB);
    }

    private User createUser(String name, String email, Role role) {
        User u = new User();
        u.setName(name);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode("StrongPass!123"));
        u.setRole(role);
        u.setActive(true);
        return userRepository.save(u);
    }

    private Employee createEmployeeEntity(String name, String email, String dept, EmploymentType type, User manager, EmployeeStatus status) {
        Employee e = new Employee();
        e.setName(name);
        e.setEmail(email);
        e.setDepartment(dept);
        e.setJobRole("Engineer");
        e.setEmploymentType(type);
        e.setLocation("Remote");
        e.setManager(manager);
        e.setStatus(status);
        e.setStartDate(LocalDate.of(2026, 1, 15));
        return employeeRepository.save(e);
    }

    @Test
    void hrAdminCanCreateListFilterAndAuditEmployeesWithoutProvisioning() throws Exception {
        EmployeeRequest req = new EmployeeRequest(
                "Alice Joiner",
                "alice@ulo.local",
                "alice-gh",
                "alice#1234",
                "Engineering",
                "Backend Engineer",
                EmploymentType.FULL_TIME,
                "Bangalore",
                managerA.getId(),
                LocalDate.of(2026, 2, 1),
                null
        );

        mockMvc.perform(post("/api/v1/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Alice Joiner"))
                .andExpect(jsonPath("$.email").value("alice@ulo.local"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.managerId").value(managerA.getId()))
                .andExpect(jsonPath("$.managerName").value("Manager A"));

        mockMvc.perform(get("/api/v1/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .param("search", "alice")
                        .param("department", "Engineering")
                        .param("employmentType", "FULL_TIME")
                        .param("status", "DRAFT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].email").value("alice@ulo.local"));

        assertThat(provisioningTaskRefRepository.count()).isZero();
        assertThat(auditLogRepository.findAll().stream()
                .anyMatch(a -> "EMPLOYEE_CREATED".equals(a.getAction()))).isTrue();
        assertThat(auditService.verifyChain().valid()).isTrue();
    }

    @Test
    void managerSeesOnlyOwnEmployeesAndCannotAccessOthers() throws Exception {
        Employee empA = createEmployeeEntity("Emp A", "empa@ulo.local", "Engineering", EmploymentType.FULL_TIME, managerA, EmployeeStatus.DRAFT);
        Employee empB = createEmployeeEntity("Emp B", "empb@ulo.local", "Finance", EmploymentType.CONTRACTOR, managerB, EmployeeStatus.DRAFT);

        mockMvc.perform(get("/api/v1/employees")
                        .header("Authorization", "Bearer " + managerAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(empA.getId()));

        mockMvc.perform(get("/api/v1/employees/" + empA.getId())
                        .header("Authorization", "Bearer " + managerAToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(empA.getId()));

        mockMvc.perform(get("/api/v1/employees/" + empB.getId())
                        .header("Authorization", "Bearer " + managerAToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(delete("/api/v1/employees/" + empB.getId())
                        .header("Authorization", "Bearer " + managerAToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void invalidFieldsAndDuplicateEmailAreRejected() throws Exception {
        createEmployeeEntity("Existing", "dup@ulo.local", "Engineering", EmploymentType.FULL_TIME, managerA, EmployeeStatus.DRAFT);

        String invalidPayload = """
                {
                  "name": "",
                  "email": "not-an-email",
                  "department": "",
                  "jobRole": "",
                  "employmentType": null,
                  "location": ""
                }
                """;
        mockMvc.perform(post("/api/v1/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.email").exists());

        EmployeeRequest dupReq = new EmployeeRequest(
                "Duplicate", "dup@ulo.local", null, null,
                "Engineering", "Engineer", EmploymentType.INTERN, "Remote",
                managerA.getId(), LocalDate.of(2026, 3, 1), null
        );
        mockMvc.perform(post("/api/v1/employees")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dupReq)))
                .andExpect(status().isConflict());
    }

    @Test
    void updatePreservesServerStatusAndAuditsUpdate() throws Exception {
        Employee emp = createEmployeeEntity("Bob", "bob@ulo.local", "Sales", EmploymentType.INTERN, managerA, EmployeeStatus.PROVISIONED);

        EmployeeRequest updateReq = new EmployeeRequest(
                "Bob Updated", "bob@ulo.local", "bob-gh", null,
                "Sales", "Account Exec", EmploymentType.FULL_TIME, "NYC",
                managerA.getId(), LocalDate.of(2026, 1, 15), LocalDate.of(2026, 12, 31)
        );

        mockMvc.perform(put("/api/v1/employees/" + emp.getId())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Bob Updated"))
                .andExpect(jsonPath("$.status").value("PROVISIONED"));

        assertThat(auditLogRepository.findAll().stream()
                .anyMatch(a -> "EMPLOYEE_UPDATED".equals(a.getAction()))).isTrue();
    }

    @Test
    void safeDeletionOnlyAllowsEligibleDraftWithoutDependencies() throws Exception {
        Employee draftClean = createEmployeeEntity("Draft Clean", "clean@ulo.local", "Engineering", EmploymentType.FULL_TIME, managerA, EmployeeStatus.DRAFT);
        Employee nonDraft = createEmployeeEntity("Provisioned", "prov@ulo.local", "Engineering", EmploymentType.FULL_TIME, managerA, EmployeeStatus.PROVISIONED);
        Employee draftWithTask = createEmployeeEntity("Draft Task", "task@ulo.local", "Engineering", EmploymentType.FULL_TIME, managerA, EmployeeStatus.DRAFT);

        Instant now = Instant.now();
        jdbcTemplate.update(
                "INSERT INTO provisioning_tasks (employee_id, target_system, operation, entitlement_key, status, attempt_count, max_attempts, created_at, updated_at) VALUES (?, ?, ?, ?, ?, 0, 3, ?, ?)",
                draftWithTask.getId(), "GITHUB", "ADD_TO_TEAM", "eng", "PENDING", now, now
        );

        mockMvc.perform(delete("/api/v1/employees/" + nonDraft.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/v1/employees/" + draftWithTask.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict());

        mockMvc.perform(delete("/api/v1/employees/" + draftClean.getId())
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());

        assertThat(employeeRepository.findById(draftClean.getId())).isEmpty();
        assertThat(auditLogRepository.findAll().stream()
                .anyMatch(a -> "EMPLOYEE_DELETED".equals(a.getAction()))).isTrue();
    }
}
