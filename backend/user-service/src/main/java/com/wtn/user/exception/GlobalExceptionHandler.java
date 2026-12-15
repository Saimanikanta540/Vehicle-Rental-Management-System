package com.wtn.user.exception;

import java.util.UUID;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail rejected(ResponseStatusException ex) {
        return problem(HttpStatus.valueOf(ex.getStatusCode().value()), ex.getReason());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail invalid(MethodArgumentNotValidException ex) {
        var result = problem(HttpStatus.BAD_REQUEST, "Check the submitted fields");
        result.setProperty("fieldErrors", ex.getFieldErrors().stream()
            .map(error -> error.getField() + " " + error.getDefaultMessage()).toList());
        return result;
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, HandlerMethodValidationException.class,
        MethodArgumentTypeMismatchException.class})
    ProblemDetail malformed() {
        return problem(HttpStatus.BAD_REQUEST, "Check user ID and profile fields");
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ProblemDetail stale() {
        return problem(HttpStatus.CONFLICT, "Reload the latest profile before editing");
    }

    private ProblemDetail problem(HttpStatus status, String message) {
        var result = ProblemDetail.forStatusAndDetail(status, message);
        result.setProperty("code", status.name());
        result.setProperty("correlationId", UUID.randomUUID().toString());
        return result;
    }
}
