package com.ulo.search;

import com.ulo.approvals.ApprovalRequest;
import com.ulo.auth.UserPrincipal;
import com.ulo.employees.Employee;
import com.ulo.policies.Policy;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.users.Role;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class GlobalSearchService {

    private static final int MAX_PER_CATEGORY = 6;
    private final EntityManager entityManager;

    public GlobalSearchService(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Transactional(readOnly = true)
    public GlobalSearchResponse search(String rawQuery, UserPrincipal principal) {
        String trimmed = rawQuery == null ? "" : rawQuery.trim();
        if (trimmed.isEmpty()) {
            return new GlobalSearchResponse("", List.of(), List.of(), List.of(), List.of(), 0);
        }

        String escaped = escapeLike(trimmed.toLowerCase());
        String pattern = "%" + escaped + "%";
        boolean isHrAdmin = principal.role() == Role.HR_ADMIN;

        List<GlobalSearchResponse.PersonSearchItem> people = searchPeople(pattern, isHrAdmin, principal.id());
        List<GlobalSearchResponse.PolicySearchItem> policies = isHrAdmin
                ? searchPolicies(pattern, trimmed)
                : List.of();
        List<GlobalSearchResponse.TaskSearchItem> tasks = searchTasks(pattern, trimmed, isHrAdmin, principal.id());
        List<GlobalSearchResponse.ApprovalSearchItem> approvals = searchApprovals(pattern, trimmed, isHrAdmin, principal.id());

        int total = people.size() + policies.size() + tasks.size() + approvals.size();
        return new GlobalSearchResponse(trimmed, people, policies, tasks, approvals, total);
    }

    private List<GlobalSearchResponse.PersonSearchItem> searchPeople(
            String pattern,
            boolean isHrAdmin,
            Long userId
    ) {
        String jpql = """
                SELECT e FROM Employee e
                WHERE (:isHrAdmin = true OR e.manager.id = :userId)
                  AND (
                    LOWER(e.name) LIKE :pattern ESCAPE '\\'
                    OR LOWER(e.email) LIKE :pattern ESCAPE '\\'
                    OR LOWER(e.employeeCode) LIKE :pattern ESCAPE '\\'
                    OR LOWER(e.department) LIKE :pattern ESCAPE '\\'
                    OR LOWER(e.jobRole) LIKE :pattern ESCAPE '\\'
                    OR LOWER(CAST(e.status AS string)) LIKE :pattern ESCAPE '\\'
                  )
                ORDER BY e.name ASC
                """;
        TypedQuery<Employee> query = entityManager.createQuery(jpql, Employee.class);
        query.setParameter("isHrAdmin", isHrAdmin);
        query.setParameter("userId", userId);
        query.setParameter("pattern", pattern);
        query.setMaxResults(MAX_PER_CATEGORY);

        return query.getResultList().stream()
                .map(e -> new GlobalSearchResponse.PersonSearchItem(
                        e.getId(),
                        e.getEmployeeCode(),
                        e.getName(),
                        e.getEmail(),
                        e.getDepartment(),
                        e.getJobRole(),
                        e.getStatus().name()
                ))
                .toList();
    }

    private List<GlobalSearchResponse.PolicySearchItem> searchPolicies(String pattern, String raw) {
        Long idMatch = parseNumericId(raw);
        String jpql = """
                SELECT p FROM Policy p
                WHERE (:idMatch IS NOT NULL AND p.id = :idMatch)
                   OR LOWER(p.name) LIKE :pattern ESCAPE '\\'
                   OR LOWER(CAST(p.trigger AS string)) LIKE :pattern ESCAPE '\\'
                   OR LOWER(p.targetSystem) LIKE :pattern ESCAPE '\\'
                   OR LOWER(p.entitlementKey) LIKE :pattern ESCAPE '\\'
                ORDER BY p.priority ASC, p.name ASC
                """;
        TypedQuery<Policy> query = entityManager.createQuery(jpql, Policy.class);
        query.setParameter("idMatch", idMatch);
        query.setParameter("pattern", pattern);
        query.setMaxResults(MAX_PER_CATEGORY);

        return query.getResultList().stream()
                .map(p -> new GlobalSearchResponse.PolicySearchItem(
                        p.getId(),
                        p.getName(),
                        p.getTrigger().name(),
                        p.getTargetSystem(),
                        p.getEntitlementKey(),
                        p.isEnabled()
                ))
                .toList();
    }

    private List<GlobalSearchResponse.TaskSearchItem> searchTasks(
            String pattern,
            String raw,
            boolean isHrAdmin,
            Long userId
    ) {
        Long idMatch = parseNumericId(raw);
        String jpql = """
                SELECT t FROM ProvisioningTask t
                JOIN FETCH t.employee e
                WHERE (:isHrAdmin = true OR e.manager.id = :userId)
                  AND (
                    (:idMatch IS NOT NULL AND t.id = :idMatch)
                    OR LOWER(e.name) LIKE :pattern ESCAPE '\\'
                    OR LOWER(CAST(t.targetSystem AS string)) LIKE :pattern ESCAPE '\\'
                    OR LOWER(CAST(t.operation AS string)) LIKE :pattern ESCAPE '\\'
                    OR LOWER(t.entitlementKey) LIKE :pattern ESCAPE '\\'
                    OR LOWER(CAST(t.status AS string)) LIKE :pattern ESCAPE '\\'
                  )
                ORDER BY t.id DESC
                """;
        TypedQuery<ProvisioningTask> query = entityManager.createQuery(jpql, ProvisioningTask.class);
        query.setParameter("isHrAdmin", isHrAdmin);
        query.setParameter("userId", userId);
        query.setParameter("idMatch", idMatch);
        query.setParameter("pattern", pattern);
        query.setMaxResults(MAX_PER_CATEGORY);

        return query.getResultList().stream()
                .map(t -> new GlobalSearchResponse.TaskSearchItem(
                        t.getId(),
                        t.getEmployee().getId(),
                        t.getEmployee().getName(),
                        t.getTargetSystem().name(),
                        t.getOperation().name(),
                        t.getEntitlementKey(),
                        t.getStatus().name()
                ))
                .toList();
    }

    private List<GlobalSearchResponse.ApprovalSearchItem> searchApprovals(
            String pattern,
            String raw,
            boolean isHrAdmin,
            Long userId
    ) {
        Long idMatch = parseNumericId(raw);
        String jpql = """
                SELECT a FROM ApprovalRequest a
                JOIN FETCH a.employee e
                WHERE (:isHrAdmin = true OR e.manager.id = :userId)
                  AND (
                    (:idMatch IS NOT NULL AND a.id = :idMatch)
                    OR LOWER(e.name) LIKE :pattern ESCAPE '\\'
                    OR LOWER(e.email) LIKE :pattern ESCAPE '\\'
                    OR LOWER(CAST(a.lifecycleAction AS string)) LIKE :pattern ESCAPE '\\'
                    OR LOWER(CAST(a.status AS string)) LIKE :pattern ESCAPE '\\'
                  )
                ORDER BY a.id DESC
                """;
        TypedQuery<ApprovalRequest> query = entityManager.createQuery(jpql, ApprovalRequest.class);
        query.setParameter("isHrAdmin", isHrAdmin);
        query.setParameter("userId", userId);
        query.setParameter("idMatch", idMatch);
        query.setParameter("pattern", pattern);
        query.setMaxResults(MAX_PER_CATEGORY);

        return query.getResultList().stream()
                .map(a -> new GlobalSearchResponse.ApprovalSearchItem(
                        a.getId(),
                        a.getEmployee().getId(),
                        a.getEmployee().getName(),
                        a.getLifecycleAction().name(),
                        a.getStatus().name()
                ))
                .toList();
    }

    private static Long parseNumericId(String raw) {
        String normalized = raw.startsWith("#") ? raw.substring(1).trim() : raw.trim();
        if (!normalized.matches("\\d{1,12}")) {
            return null;
        }
        try {
            return Long.parseLong(normalized);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String escapeLike(String input) {
        return input
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
