package com.recime.recipes.exception;

/**
 * Thrown when an RSQL filter expression cannot be parsed or references an unknown field.
 * Mapped to HTTP 400 Bad Request by {@link GlobalExceptionHandler}.
 */
public class InvalidFilterException extends RuntimeException {

    private final String filter;

    public InvalidFilterException(String filter, Throwable cause) {
        super("Invalid filter expression: " + filter, cause);
        this.filter = filter;
    }

    public String getFilter() {
        return filter;
    }
}
