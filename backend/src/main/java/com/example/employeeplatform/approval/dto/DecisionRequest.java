package com.example.employeeplatform.approval.dto;

import jakarta.validation.constraints.Size;

/** Optional private comments recorded with a decision. */
public record DecisionRequest(
        @Size(max = 2000, message = "Comments must be at most 2000 characters") String comments) {
}
