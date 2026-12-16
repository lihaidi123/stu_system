package edu.stusystem.common;

/** A known account contact unique-index collision identified by the persistence layer. */
public final class AccountContactConflictException extends RuntimeException {
    private final Field field;

    public AccountContactConflictException(Field field, Throwable cause) {
        super("Account contact uniqueness conflict", cause);
        this.field = field;
    }

    public Field field() {
        return field;
    }

    public enum Field { EMAIL, PHONE }
}
