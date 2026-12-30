package com.example.employeeplatform.config;

import com.example.employeeplatform.approval.entity.ApprovalHistory;
import com.example.employeeplatform.approval.entity.Decision;
import com.example.employeeplatform.approval.repository.ApprovalHistoryRepository;
import com.example.employeeplatform.audit.entity.AuditAction;
import com.example.employeeplatform.audit.entity.AuditLog;
import com.example.employeeplatform.audit.repository.AuditLogRepository;
import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.RoleName;
import com.example.employeeplatform.employee.repository.EmployeeRepository;
import com.example.employeeplatform.employee.repository.RoleRepository;
import com.example.employeeplatform.notification.entity.Notification;
import com.example.employeeplatform.notification.entity.NotificationType;
import com.example.employeeplatform.notification.repository.NotificationRepository;
import com.example.employeeplatform.request.entity.EmployeeRequest;
import com.example.employeeplatform.request.entity.RequestType;
import com.example.employeeplatform.request.enums.RequestStatus;
import com.example.employeeplatform.request.repository.EmployeeRequestRepository;
import com.example.employeeplatform.request.repository.RequestTypeRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds a realistic demo organisation with request history when the {@code demo} profile is
 * active and the employees table is empty. Never enable this profile in production.
 *
 * <p>All demo accounts share the password given in {@code app.demo.password}
 * (env {@code DEMO_PASSWORD}); there is deliberately no built-in default.
 *
 * <p>All dates are relative to "today", so the data always looks current: completed requests
 * in the past, people away today, upcoming approved leave and a queue of pending approvals.
 * Every request gets the same records the real workflows produce (approval history, audit
 * entries and in-app notifications), written through the same guarded repository updates.
 *
 * <pre>
 * Diana Director (MANAGER)
 *  ├─ Sam Senior (MANAGER) ─ Head of Engineering
 *  │   ├─ Mia Manager (MANAGER) ─ Alice, Bob, Priya, Rahul, Chen*
 *  │   └─ Omar Khan (MANAGER)   ─ Sofia, Liam, Aisha
 *  ├─ Nina Rossi (MANAGER) ─ Operations ─ Karan, Emma, Yuki, Tom (inactive)
 *  ├─ Hana HR (HR), Grace Lee (HR)
 * Adam Admin (ADMIN)            no manager
 * Victor Newman                 new joiner, no manager yet (cannot submit)
 * * Chen moved from Omar to Mia; his old request keeps Omar as approver.
 * </pre>
 */
@Component
@Profile("demo")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final String ADMIN = "EMP007";

    private record EmployeeSeed(String code, String name, String email, String managerCode,
                                boolean active, RoleName... roles) {
    }

    /**
     * @param startOffset      start date relative to today (negative = past)
     * @param days             length in calendar days
     * @param submittedDaysAgo when it was submitted
     * @param edited           whether the employee edited it once while pending (end date + 1)
     * @param approverOverride approver code when it differs from the current manager
     */
    private record RequestSeed(String owner, String type, int startOffset, int days, String reason,
                               RequestStatus outcome, int submittedDaysAgo, String comment,
                               boolean edited, String approverOverride) {
    }

    private static final List<EmployeeSeed> EMPLOYEES = List.of(
            new EmployeeSeed("EMP001", "Diana Director", "diana.director@example.com", null, true, RoleName.MANAGER),
            new EmployeeSeed("EMP002", "Sam Senior", "sam.senior@example.com", "EMP001", true, RoleName.MANAGER),
            new EmployeeSeed("EMP003", "Mia Manager", "mia.manager@example.com", "EMP002", true, RoleName.MANAGER),
            new EmployeeSeed("EMP011", "Omar Khan", "omar.khan@example.com", "EMP002", true, RoleName.MANAGER),
            new EmployeeSeed("EMP015", "Nina Rossi", "nina.rossi@example.com", "EMP001", true, RoleName.MANAGER),
            new EmployeeSeed("EMP004", "Alice Employee", "alice.employee@example.com", "EMP003", true),
            new EmployeeSeed("EMP005", "Bob Employee", "bob.employee@example.com", "EMP003", true),
            new EmployeeSeed("EMP008", "Priya Sharma", "priya.sharma@example.com", "EMP003", true),
            new EmployeeSeed("EMP009", "Rahul Verma", "rahul.verma@example.com", "EMP003", true),
            new EmployeeSeed("EMP010", "Chen Wei", "chen.wei@example.com", "EMP011", true),
            new EmployeeSeed("EMP012", "Sofia Garcia", "sofia.garcia@example.com", "EMP011", true),
            new EmployeeSeed("EMP013", "Liam Brown", "liam.brown@example.com", "EMP011", true),
            new EmployeeSeed("EMP014", "Aisha Patel", "aisha.patel@example.com", "EMP011", true),
            new EmployeeSeed("EMP016", "Karan Mehta", "karan.mehta@example.com", "EMP015", true),
            new EmployeeSeed("EMP017", "Emma Wilson", "emma.wilson@example.com", "EMP015", true),
            new EmployeeSeed("EMP018", "Yuki Tanaka", "yuki.tanaka@example.com", "EMP015", true),
            new EmployeeSeed("EMP021", "Tom Former", "tom.former@example.com", "EMP015", false),
            new EmployeeSeed("EMP006", "Hana HR", "hana.hr@example.com", "EMP001", true, RoleName.HR),
            new EmployeeSeed("EMP019", "Grace Lee", "grace.lee@example.com", "EMP001", true, RoleName.HR),
            new EmployeeSeed(ADMIN, "Adam Admin", "adam.admin@example.com", null, true, RoleName.ADMIN),
            new EmployeeSeed("EMP020", "Victor Newman", "victor.newman@example.com", null, true));

    private static final RequestStatus P = RequestStatus.PENDING;
    private static final RequestStatus A = RequestStatus.APPROVED;
    private static final RequestStatus R = RequestStatus.REJECTED;
    private static final RequestStatus C = RequestStatus.CANCELLED;

    private static final List<RequestSeed> REQUESTS = List.of(
            // ---- completed, in the past
            new RequestSeed("EMP004", "LEAVE", -40, 3, "Family wedding in Jaipur", A, 55, "Enjoy the celebrations!", false, null),
            new RequestSeed("EMP005", "WFH", -30, 1, "Internet installation at the new flat", A, 33, null, false, null),
            new RequestSeed("EMP008", "LEAVE", -21, 5, "Annual vacation", A, 45,
                    "Approved. Please hand over the release checklist to Rahul.", false, null),
            new RequestSeed("EMP009", "WFH", -14, 2, "Plumber visit", R, 16,
                    "Sprint demo that week needs you on site. Please pick another date.", false, null),
            new RequestSeed("EMP012", "LEAVE", -10, 2, "Sick leave - fever", A, 10, "Get well soon.", false, null),
            new RequestSeed("EMP010", "LEAVE", -25, 2, "Moving house", A, 30, "Good luck with the move.", false, "EMP011"),
            new RequestSeed("EMP016", "WFH", -7, 1, "Waiting for a courier delivery", C, 9, null, false, null),
            new RequestSeed("EMP003", "LEAVE", -18, 2, "Personal errands", A, 25, null, false, null),
            new RequestSeed("EMP017", "LEAVE", -5, 1, "Doctor appointment", A, 8, null, false, null),
            // ---- in progress today
            new RequestSeed("EMP005", "LEAVE", -1, 3, "Short break with family", A, 12, "Approved, have a good break.", false, null),
            new RequestSeed("EMP013", "WFH", 0, 1, "Car in for service", A, 3, null, false, null),
            new RequestSeed("EMP018", "WFH", -2, 5, "Recovering from minor surgery", A, 6,
                    "Take care and keep the workload light this week.", false, null),
            // ---- upcoming, decided
            new RequestSeed("EMP004", "WFH", 6, 2, "Electrician visit", A, 4, null, false, null),
            new RequestSeed("EMP014", "LEAVE", 14, 5, "Trip to Kerala", A, 10, "Approved, enjoy!", false, null),
            new RequestSeed("EMP011", "LEAVE", 20, 3, "Conference followed by vacation", A, 7, null, false, null),
            new RequestSeed("EMP002", "LEAVE", 30, 5, "Year-end holiday", A, 9, "Approved. Diana", false, null),
            new RequestSeed("EMP016", "LEAVE", 9, 4, "Extended weekend trip", R, 5,
                    "Quarter-end close needs the full team. Can we look at the week after?", false, null),
            new RequestSeed("EMP008", "WFH", 3, 1, "Home maintenance", C, 6, null, false, null),
            // ---- pending approval queue
            new RequestSeed("EMP004", "LEAVE", 21, 4, "Sister's graduation abroad", P, 4, null, true, null),
            new RequestSeed("EMP009", "LEAVE", 12, 2, "Festival at hometown", P, 3, null, false, null),
            new RequestSeed("EMP005", "WFH", 8, 1, "Parent-teacher meeting", P, 1, null, false, null),
            new RequestSeed("EMP010", "WFH", 5, 2, "Home internet upgrade", P, 2, null, false, null),
            new RequestSeed("EMP012", "LEAVE", 25, 3, "Family function", P, 0, null, false, null),
            new RequestSeed("EMP017", "WFH", 4, 1, "Boiler repair", P, 1, null, false, null),
            new RequestSeed("EMP003", "WFH", 10, 1, "Personal appointment", P, 2, null, false, null),
            new RequestSeed("EMP015", "LEAVE", 40, 5, "Annual leave", P, 1, null, false, null),
            new RequestSeed("EMP019", "WFH", 7, 1, "Personal work at home", P, 1, null, false, null),
            new RequestSeed("EMP013", "LEAVE", 35, 10, "Paternity leave", P, 5, null, true, null));

    private final EmployeeRepository employeeRepository;
    private final RoleRepository roleRepository;
    private final RequestTypeRepository requestTypeRepository;
    private final EmployeeRequestRepository requestRepository;
    private final ApprovalHistoryRepository approvalHistoryRepository;
    private final AuditLogRepository auditLogRepository;
    private final NotificationRepository notificationRepository;
    private final PasswordEncoder passwordEncoder;
    private final EntityManager entityManager;
    private final Clock clock;
    private final String demoPassword;

    private final Map<String, Long> ids = new HashMap<>();
    private final Map<String, String> names = new HashMap<>();
    private final Map<String, String> managerOf = new HashMap<>();

    public DemoDataSeeder(EmployeeRepository employeeRepository, RoleRepository roleRepository,
                          RequestTypeRepository requestTypeRepository, EmployeeRequestRepository requestRepository,
                          ApprovalHistoryRepository approvalHistoryRepository, AuditLogRepository auditLogRepository,
                          NotificationRepository notificationRepository, PasswordEncoder passwordEncoder,
                          EntityManager entityManager, Clock clock,
                          @Value("${app.demo.password:}") String demoPassword) {
        this.employeeRepository = employeeRepository;
        this.roleRepository = roleRepository;
        this.requestTypeRepository = requestTypeRepository;
        this.requestRepository = requestRepository;
        this.approvalHistoryRepository = approvalHistoryRepository;
        this.auditLogRepository = auditLogRepository;
        this.notificationRepository = notificationRepository;
        this.passwordEncoder = passwordEncoder;
        this.entityManager = entityManager;
        this.clock = clock;
        this.demoPassword = demoPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (employeeRepository.count() > 0) {
            log.info("Demo data not seeded: the employees table already contains data.");
            return;
        }
        if (demoPassword == null || demoPassword.isBlank() || demoPassword.length() < 8) {
            throw new IllegalStateException("The demo profile needs DEMO_PASSWORD (app.demo.password), "
                    + "at least 8 characters, to set the demo accounts' password.");
        }
        ids.clear();
        names.clear();
        managerOf.clear();
        Instant now = Instant.now(clock);
        LocalDate today = LocalDate.now(clock.withZone(ZoneOffset.UTC));

        seedEmployees(now);
        moveChenToMia(now);
        for (RequestSeed seed : REQUESTS) {
            seedRequest(seed, today, now);
        }
        log.warn("Demo data seeded: {} employees, {} requests. All demo accounts use DEMO_PASSWORD. "
                + "Do not use in production.", EMPLOYEES.size(), REQUESTS.size());
    }

    // ------------------------------------------------------------------ employees

    private void seedEmployees(Instant now) {
        String hash = passwordEncoder.encode(demoPassword);
        for (EmployeeSeed s : EMPLOYEES) {
            Employee e = new Employee(s.code(), s.name(), s.email());
            e.setPasswordHash(hash);
            e.setActive(s.active());
            if (s.managerCode() != null) {
                e.setManager(employee(s.managerCode()));
            }
            EnumSet<RoleName> roles = EnumSet.of(RoleName.EMPLOYEE);
            roles.addAll(List.of(s.roles()));
            e.getRoles().addAll(roleRepository.findByNameIn(roles));
            ids.put(s.code(), employeeRepository.save(e).getId());
            names.put(s.code(), s.name());
            managerOf.put(s.code(), s.managerCode());
        }
        employeeRepository.flush();
        audit(ADMIN, AuditAction.EMPLOYEE_CREATED, AuditLog.ENTITY_EMPLOYEE, ids.get("EMP020"),
                meta("employeeCode", "EMP020", "managerId", null, "roles", List.of("EMPLOYEE")),
                now.minus(Duration.ofDays(1)));
    }

    /** Re-org: Chen moves teams. His earlier request keeps its original approver (doc 2.1). */
    private void moveChenToMia(Instant now) {
        Employee chen = employeeRepository.findById(ids.get("EMP010")).orElseThrow();
        chen.setManager(employee("EMP003"));
        employeeRepository.flush();
        managerOf.put("EMP010", "EMP003");
        audit(ADMIN, AuditAction.EMPLOYEE_MANAGER_CHANGED, AuditLog.ENTITY_EMPLOYEE, ids.get("EMP010"),
                meta("oldManagerId", ids.get("EMP011"), "newManagerId", ids.get("EMP003")),
                now.minus(Duration.ofDays(20)));
    }

    // ------------------------------------------------------------------ requests

    private void seedRequest(RequestSeed s, LocalDate today, Instant now) {
        String approver = s.approverOverride() != null ? s.approverOverride() : managerOf.get(s.owner());
        RequestType type = requestTypeRepository.findByCodeIgnoreCase(s.type()).orElseThrow();
        LocalDate start = today.plusDays(s.startOffset());
        LocalDate end = start.plusDays(s.days() - 1L);
        boolean edited = s.edited() && s.days() > 1;
        LocalDate initialEnd = edited ? end.minusDays(1) : end;

        Instant submitted = clamp(today.minusDays(s.submittedDaysAgo()).atTime(9, 30).toInstant(ZoneOffset.UTC),
                now.minus(Duration.ofMinutes(30)));
        long id = requestRepository.save(new EmployeeRequest(employee(s.owner()), type, employee(approver),
                start, initialEnd, s.reason(), submitted)).getId();
        requestRepository.flush();

        boolean pending = s.outcome() == RequestStatus.PENDING;
        audit(s.owner(), AuditAction.REQUEST_CREATED, AuditLog.ENTITY_REQUEST, id,
                meta("requestType", type.getCode(), "startDate", start.toString(), "endDate", initialEnd.toString(),
                        "assignedApproverId", ids.get(approver)), submitted);
        notify(approver, id, NotificationType.NEW_REQUEST, submitted, !pending,
                "%s submitted a %s request (%s to %s) for your approval."
                        .formatted(names.get(s.owner()), type.getName(), start, initialEnd));

        long version = 0;
        if (edited) {
            Instant editedAt = clamp(submitted.plus(Duration.ofMinutes(45)), now.minus(Duration.ofMinutes(20)));
            requestRepository.updatePending(id, ids.get(s.owner()), version, type, start, end, s.reason(), editedAt);
            version++;
            audit(s.owner(), AuditAction.REQUEST_UPDATED, AuditLog.ENTITY_REQUEST, id,
                    meta("endDate", Map.of("from", initialEnd.toString(), "to", end.toString()),
                            "changedFields", List.of("endDate")), editedAt);
            notify(approver, id, NotificationType.REQUEST_UPDATED, editedAt, false,
                    "%s updated their %s request (now %s to %s)."
                            .formatted(names.get(s.owner()), type.getName(), start, end));
        }

        switch (s.outcome()) {
            case APPROVED, REJECTED -> {
                Decision decision = s.outcome() == RequestStatus.APPROVED ? Decision.APPROVED : Decision.REJECTED;
                Instant decidedAt = clamp(submitted.plus(Duration.ofHours(5)), now.minus(Duration.ofMinutes(10)));
                requestRepository.decide(id, ids.get(approver), s.outcome(), decidedAt);
                approvalHistoryRepository.save(new ApprovalHistory(entityManager.getReference(EmployeeRequest.class, id),
                        employee(approver), decision, s.comment(), decidedAt));
                audit(approver, decision == Decision.APPROVED ? AuditAction.REQUEST_APPROVED : AuditAction.REQUEST_REJECTED,
                        AuditLog.ENTITY_REQUEST, id,
                        meta("decision", decision.name(), "hasComments", s.comment() != null), decidedAt);
                notify(s.owner(), id,
                        decision == Decision.APPROVED ? NotificationType.REQUEST_APPROVED : NotificationType.REQUEST_REJECTED,
                        decidedAt, decidedAt.isBefore(now.minus(Duration.ofDays(3))),
                        "Your %s request (%s to %s) was %s by %s."
                                .formatted(type.getName(), start, end, decision.name().toLowerCase(), names.get(approver)));
            }
            case CANCELLED -> {
                Instant cancelledAt = clamp(submitted.plus(Duration.ofHours(3)), now.minus(Duration.ofMinutes(10)));
                requestRepository.cancelPending(id, ids.get(s.owner()), cancelledAt);
                audit(s.owner(), AuditAction.REQUEST_CANCELLED, AuditLog.ENTITY_REQUEST, id,
                        meta("previousStatus", RequestStatus.PENDING.name()), cancelledAt);
                notify(approver, id, NotificationType.REQUEST_CANCELLED, cancelledAt, true,
                        "%s cancelled their %s request (%s to %s)."
                                .formatted(names.get(s.owner()), type.getName(), start, end));
            }
            case PENDING -> {
                // stays in the approver's queue; reminders are generated by the scheduler
            }
        }
    }

    // ------------------------------------------------------------------ helpers

    private Employee employee(String code) {
        return employeeRepository.getReferenceById(ids.get(code));
    }

    private void audit(String actorCode, AuditAction action, String entityType, Long entityId,
                       Map<String, Object> metadata, Instant at) {
        auditLogRepository.save(new AuditLog(employee(actorCode), action, entityType, entityId, metadata, at));
    }

    private void notify(String userCode, long requestId, NotificationType type, Instant at, boolean read,
                        String message) {
        Notification n = notificationRepository.save(new Notification(employee(userCode),
                entityManager.getReference(EmployeeRequest.class, requestId), message, type, at));
        if (read) {
            notificationRepository.markRead(n.getId(), ids.get(userCode));
        }
    }

    private static Map<String, Object> meta(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }

    private static Instant clamp(Instant value, Instant latest) {
        return value.isAfter(latest) ? latest : value;
    }
}
