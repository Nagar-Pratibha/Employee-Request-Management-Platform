package com.example.employeeplatform.support;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.employee.entity.RoleName;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.MvcResult;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Standard hierarchy used by the scenario tests (design doc 2.1 example):
 * <pre>
 * director D (MANAGER)
 *  ├─ senior manager C (MANAGER)
 *  │   └─ manager B (MANAGER)
 *  │       ├─ employee A
 *  │       └─ employee A2
 *  ├─ other manager X (MANAGER)
 *  └─ hr H (HR)
 * admin Z (ADMIN, no manager)
 * </pre>
 */
public abstract class OrgFixture extends IntegrationTestBase {

    protected Employee director;
    protected Employee seniorManager;
    protected Employee manager;
    protected Employee employeeA;
    protected Employee employeeA2;
    protected Employee otherManager;
    protected Employee hr;
    protected Employee admin;

    protected static final LocalDate START = LocalDate.of(2027, 1, 11);
    protected static final LocalDate END = LocalDate.of(2027, 1, 13);
    protected static final String SECRET_REASON = "Medical appointment - confidential";

    @BeforeEach
    void buildOrg() {
        director = manager("D001", "Director D", null);
        seniorManager = manager("C001", "Senior Manager C", director);
        manager = manager("B001", "Manager B", seniorManager);
        employeeA = employee("A001", "Employee A", manager);
        employeeA2 = employee("A002", "Employee A2", manager);
        otherManager = manager("X001", "Other Manager X", director);
        hr = employee("H001", "HR H", director, RoleName.HR);
        admin = employee("Z001", "Admin Z", null, RoleName.ADMIN);
    }

    protected Map<String, Object> createBody(String typeCode, LocalDate start, LocalDate end, String reason) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("requestTypeId", typeId(typeCode));
        body.put("startDate", start.toString());
        body.put("endDate", end.toString());
        body.put("reason", reason);
        return body;
    }

    /** Submits a LEAVE request as the given employee and returns its id. */
    protected long submitLeave(Employee owner) throws Exception {
        return submit(owner, "LEAVE", START, END);
    }

    protected long submit(Employee owner, String type, LocalDate start, LocalDate end) throws Exception {
        MvcResult result = mvc.perform(as(owner, post("/api/requests"))
                        .content(body(createBody(type, start, end, SECRET_REASON))))
                .andExpect(status().isCreated())
                .andReturn();
        return read(result).get("id").asLong();
    }

    protected void approve(Employee approver, long requestId, String comments) throws Exception {
        mvc.perform(as(approver, post("/api/manager/requests/{id}/approve", requestId))
                        .content(body(Map.of("comments", comments))))
                .andExpect(status().isOk());
    }
}
