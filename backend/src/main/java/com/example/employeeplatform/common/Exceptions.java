package com.example.employeeplatform.common;

/** Namespace holder for the domain exceptions translated by {@link GlobalExceptionHandler}. */
public final class Exceptions {

    private Exceptions() {
    }

    /** Resource does not exist (or is not visible to the caller). HTTP 404. */
    public static class NotFoundException extends RuntimeException {
        public NotFoundException(String message) {
            super(message);
        }
    }

    /** Authenticated caller is not allowed to perform the operation. HTTP 403. */
    public static class ForbiddenOperationException extends RuntimeException {
        public ForbiddenOperationException(String message) {
            super(message);
        }
    }

    /** Operation conflicts with the current state (not PENDING, stale version, ...). HTTP 409. */
    public static class ConflictException extends RuntimeException {
        public ConflictException(String message) {
            super(message);
        }
    }

    /** Well-formed request that violates a business rule. HTTP 422. */
    public static class BusinessValidationException extends RuntimeException {
        public BusinessValidationException(String message) {
            super(message);
        }
    }
}
