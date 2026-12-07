package com.ulo.employees;

import com.ulo.approvals.ApprovalRequestRefRepository;
import com.ulo.audit.AuditService;
import com.ulo.auth.AccessControlService;
import com.ulo.auth.UserPrincipal;
import com.ulo.common.dto.PagedResponse;
import com.ulo.common.exception.BadRequestException;
import com.ulo.common.exception.ConflictException;
import com.ulo.common.exception.ForbiddenException;
import com.ulo.common.exception.ResourceNotFoundException;
import com.ulo.grants.AccessGrantRefRepository;
import com.ulo.provisioning.ProvisioningTaskRefRepository;
import com.ulo.residue.ResidueFindingRefRepository;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final AccessControlService accessControlService;
    private final AuditService auditService;
    private final ApprovalRequestRefRepository approvalRequestRefRepository;
    private final ProvisioningTaskRefRepository provisioningTaskRefRepository;
    private final AccessGrantRefRepository accessGrantRefRepository;
    private final ResidueFindingRefRepository residueFindingRefRepository;

    public EmployeeService(EmployeeRepository employeeRepository,
                           UserRepository userRepository,
                           AccessControlService accessControlService,
                           AuditService auditService,
                           ApprovalRequestRefRepository approvalRequestRefRepository,
                           ProvisioningTaskRefRepository provisioningTaskRefRepository,
                           AccessGrantRefRepository accessGrantRefRepository,
                           ResidueFindingRefRepository residueFindingRefRepository) {
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.accessControlService = accessControlService;
        this.auditService = auditService;
        this.approvalRequestRefRepository = approvalRequestRefRepository;
        this.provisioningTaskRefRepository = provisioningTaskRefRepository;
        this.accessGrantRefRepository = accessGrantRefRepository;
        this.residueFindingRefRepository = residueFindingRefRepository;
    }

    @Transactional(readOnly = true)
    public PagedResponse<EmployeeResponse> listEmployees(
            String search,
            EmployeeStatus status,
            String department,
            EmploymentType employmentType,
            String location,
            Long requestedManagerId,
            Pageable pageable,
            UserPrincipal principal
    ) {
        Long scopedManagerId = principal.role() == Role.MANAGER ? principal.id() : requestedManagerId;
        Specification<Employee> spec = EmployeeSpecifications.withFilters(
                search, status, department, employmentType, location, scopedManagerId
        );
        Page<EmployeeResponse> page = employeeRepository.findAll(spec, pageable).map(EmployeeResponse::from);
        return PagedResponse.from(page);
    }

    @Transactional(readOnly = true)
    public EmployeeResponse getEmployee(Long id, UserPrincipal principal) {
        Employee employee = findAndAuthorize(id, principal);
        return EmployeeResponse.from(employee);
    }

    @Transactional
    public EmployeeResponse createEmployee(EmployeeRequest request, UserPrincipal principal) {
        String normalizedEmail = request.email().trim().toLowerCase();
        if (employeeRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ConflictException("An employee with this email already exists");
        }
        validateDates(request);

        User manager = resolveManagerForCreate(request.managerId(), principal);

        Employee employee = new Employee();
        applyRequestFields(employee, request, normalizedEmail, manager);
        employee.setStatus(EmployeeStatus.DRAFT);

        Employee saved = employeeRepository.save(employee);
        auditService.record(
                principal.email(),
                "EMPLOYEE_CREATED",
                "EMPLOYEE",
                String.valueOf(saved.getId()),
                buildAuditPayload(saved)
        );
        return EmployeeResponse.from(saved);
    }

    @Transactional
    public EmployeeResponse updateEmployee(Long id, EmployeeRequest request, UserPrincipal principal) {
        Employee employee = findAndAuthorize(id, principal);

        String normalizedEmail = request.email().trim().toLowerCase();
        if (employeeRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, id)) {
            throw new ConflictException("An employee with this email already exists");
        }
        validateDates(request);

        User manager = resolveManagerForUpdate(request.managerId(), employee.getManager(), principal);
        applyRequestFields(employee, request, normalizedEmail, manager);

        Employee saved = employeeRepository.save(employee);
        auditService.record(
                principal.email(),
                "EMPLOYEE_UPDATED",
                "EMPLOYEE",
                String.valueOf(saved.getId()),
                buildAuditPayload(saved)
        );
        return EmployeeResponse.from(saved);
    }

    @Transactional
    public void deleteEmployee(Long id, UserPrincipal principal) {
        Employee employee = findAndAuthorize(id, principal);

        if (employee.getStatus() != EmployeeStatus.DRAFT) {
            throw new ConflictException("Only DRAFT employees can be deleted");
        }
        if (hasDependentRecords(id)) {
            throw new ConflictException("Cannot delete employee with dependent lifecycle records");
        }

        Map<String, Object> payload = buildAuditPayload(employee);
        employeeRepository.delete(employee);
        auditService.record(
                principal.email(),
                "EMPLOYEE_DELETED",
                "EMPLOYEE",
                String.valueOf(id),
                payload
        );
    }

    private Employee findAndAuthorize(Long id, UserPrincipal principal) {
        Employee employee = employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
        Long managerId = employee.getManager() != null ? employee.getManager().getId() : null;
        if (!accessControlService.canAccessEmployee(principal, managerId)) {
            throw new ForbiddenException("Access denied");
        }
        return employee;
    }

    private void validateDates(EmployeeRequest request) {
        if (request.startDate() != null && request.expiryDate() != null
                && request.expiryDate().isBefore(request.startDate())) {
            throw new BadRequestException("Expiry date cannot be before start date");
        }
    }

    private User resolveManagerForCreate(Long requestedManagerId, UserPrincipal principal) {
        if (principal.role() == Role.MANAGER) {
            if (requestedManagerId != null && !requestedManagerId.equals(principal.id())) {
                throw new ForbiddenException("Managers cannot assign employees to another manager");
            }
            return userRepository.findById(principal.id())
                    .orElseThrow(() -> new ResourceNotFoundException("Authenticated manager not found"));
        }
        if (requestedManagerId == null) {
            return null;
        }
        return userRepository.findById(requestedManagerId)
                .orElseThrow(() -> new BadRequestException("Specified manager does not exist"));
    }

    private User resolveManagerForUpdate(Long requestedManagerId, User currentManager, UserPrincipal principal) {
        if (principal.role() == Role.MANAGER) {
            if (requestedManagerId != null && !requestedManagerId.equals(principal.id())) {
                throw new ForbiddenException("Managers cannot reassign employees to another manager");
            }
            return currentManager;
        }
        if (requestedManagerId == null) {
            return null;
        }
        return userRepository.findById(requestedManagerId)
                .orElseThrow(() -> new BadRequestException("Specified manager does not exist"));
    }

    private void applyRequestFields(Employee employee, EmployeeRequest request, String normalizedEmail, User manager) {
        employee.setName(request.name().trim());
        employee.setEmail(normalizedEmail);
        employee.setGithubUsername(trimToNull(request.githubUsername()));
        employee.setDiscordId(trimToNull(request.discordId()));
        employee.setDepartment(request.department().trim());
        employee.setJobRole(request.jobRole().trim());
        employee.setEmploymentType(request.employmentType());
        employee.setLocation(request.location().trim());
        employee.setManager(manager);
        employee.setStartDate(request.startDate());
        employee.setExpiryDate(request.expiryDate());
        employee.setEndDate(request.expiryDate());
    }

    private boolean hasDependentRecords(Long employeeId) {
        return approvalRequestRefRepository.existsByEmployeeId(employeeId)
                || provisioningTaskRefRepository.existsByEmployeeId(employeeId)
                || accessGrantRefRepository.existsByEmployeeId(employeeId)
                || residueFindingRefRepository.existsByEmployeeId(employeeId);
    }

    private Map<String, Object> buildAuditPayload(Employee employee) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("employeeId", employee.getId());
        payload.put("email", employee.getEmail());
        payload.put("department", employee.getDepartment());
        payload.put("jobRole", employee.getJobRole());
        payload.put("employmentType", employee.getEmploymentType().name());
        payload.put("location", employee.getLocation());
        payload.put("status", employee.getStatus().name());
        payload.put("managerId", employee.getManager() != null ? employee.getManager().getId() : null);
        return payload;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
