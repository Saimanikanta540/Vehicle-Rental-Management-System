package com.wtn.auth.exception;

import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<ProblemDetail> rejected(ResponseStatusException ex) {
        var status = HttpStatus.valueOf(ex.getStatusCode().value());
        var response = ResponseEntity.status(status);
        if (status == HttpStatus.TOO_MANY_REQUESTS) response.header("Retry-After", "60");
        return response.body(problem(status, ex.getReason()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalid(MethodArgumentNotValidException ex) {
        var result = problem(HttpStatus.BAD_REQUEST, "Check the submitted fields");
        result.setProperty("fieldErrors", ex.getFieldErrors().stream()
            .map(error -> error.getField() + " " + error.getDefaultMessage()).toList());
        return result;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingRequestHeaderException.class,
        MethodArgumentTypeMismatchException.class})
    ProblemDetail malformed() {
        return problem(HttpStatus.BAD_REQUEST, "Check JSON fields and Idempotency-Key UUID");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ProblemDetail duplicate() {
        return problem(HttpStatus.CONFLICT, "Email or registration key already used");
    }

    private ProblemDetail problem(HttpStatus status, String message) {
        var result = ProblemDetail.forStatusAndDetail(status, message);
        result.setProperty("code", status.name());
        result.setProperty("correlationId", UUID.randomUUID().toString());
        return result;
    }
}
