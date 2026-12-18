package com.wtn.notification.exception;

import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.dao.*;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.*;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler
    ProblemDetail failure(ApiFailure ex, HttpServletRequest request) {
        return problem(ex.status, ex.code, ex.getMessage(), request);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, ServletRequestBindingException.class,
        MethodArgumentTypeMismatchException.class, HandlerMethodValidationException.class})
    ProblemDetail malformed(HttpServletRequest request) {
        return problem(400, "INVALID_REQUEST", "Check headers, parameters and JSON types", request);
    }

    @ExceptionHandler({DataAccessResourceFailureException.class,
        org.springframework.transaction.CannotCreateTransactionException.class})
    ProblemDetail unavailable(HttpServletRequest request) {
        return problem(503, "UNAVAILABLE", "Database unavailable", request);
    }

    private ProblemDetail problem(int status, String code, String message, HttpServletRequest request) {
        ProblemDetail result = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(status), message);
        result.setInstance(java.net.URI.create(request.getRequestURI()));
        result.setProperty("code", code);
        result.setProperty("correlationId", UUID.randomUUID().toString());
        return result;
    }
}
