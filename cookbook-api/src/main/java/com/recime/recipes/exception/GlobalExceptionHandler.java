package com.recime.recipes.exception;

import com.recime.recipes.domain.DietaryTag;
import io.github.perplexhub.rsql.RSQLException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;
import java.util.Arrays;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(ResourceNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErrorResponse(404, "Not Found", ex.getMessage(), Instant.now()));
    }

    // Handles @Valid failures (blank title, servings < 1, etc.)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> fe.getField() + ": " + fe.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse(400, "Bad Request", message, Instant.now()));
    }

    // Handles malformed JSON or unknown enum values (e.g. dietaryTags: ["UNKNOWN"])
    // Valid tag names are derived dynamically from the DietaryTag enum so this message
    // stays accurate as new tags are added.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleNotReadable(HttpMessageNotReadableException ex) {
        String validTags = Arrays.stream(DietaryTag.values())
                .map(Enum::name)
                .collect(Collectors.joining(", "));
        String message = "Malformed request body. Valid dietaryTags values are: " + validTags + ".";
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse(400, "Bad Request", message, Instant.now()));
    }

    // Handles invalid path/query param types (e.g. /recipes/not-a-uuid or ?tags=INVALID)
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String message = String.format("Invalid value '%s' for parameter '%s'.", ex.getValue(), ex.getName());
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse(400, "Bad Request", message, Instant.now()));
    }

    // Handles invalid RSQL filter expressions — bad syntax or unknown field names.
    // RSQLException covers both parse errors (RSQLParserException) and path-resolution
    // failures (e.g. unknown field, type mismatch) since they all extend RSQLException.
    @ExceptionHandler(RSQLException.class)
    public ResponseEntity<ErrorResponse> handleRSQL(RSQLException ex) {
        String message = "Invalid filter: " + sanitizeRsqlMessage(ex);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse(400, "Bad Request", message, Instant.now()));
    }

    // Handles any RSQL error that the library surfaced as a non-RSQLException type
    // (e.g. RSQLParserException wrapped in RuntimeException, IllegalArgumentException
    // for unknown field names). The service normalises all such cases into this type.
    @ExceptionHandler(InvalidFilterException.class)
    public ResponseEntity<ErrorResponse> handleInvalidFilter(InvalidFilterException ex) {
        String message = "Invalid filter: " + sanitizeRsqlMessage(ex);
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new ErrorResponse(400, "Bad Request", message, Instant.now()));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleGeneric(Exception ex) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ErrorResponse(500, "Internal Server Error", "An unexpected error occurred", Instant.now()));
    }

    /**
     * Strips internal class names and stack details from RSQL error messages so the
     * response is readable without leaking implementation internals.
     */
    private static String sanitizeRsqlMessage(Exception ex) {
        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
        String raw = cause.getMessage() != null ? cause.getMessage() : ex.getMessage();
        if (raw == null) return "check your filter syntax and field names";
        // Drop everything after the first newline (stack fragments)
        int nl = raw.indexOf('\n');
        return nl > 0 ? raw.substring(0, nl).trim() : raw.trim();
    }
}
