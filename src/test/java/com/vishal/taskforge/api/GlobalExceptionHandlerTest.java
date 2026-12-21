package com.vishal.taskforge.api;

import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link GlobalExceptionHandler}: each handler must produce the
 * documented status and JSON body.
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void validationErrorsReturn400WithFieldMessages() {
        BeanPropertyBindingResult bindingResult =
                new BeanPropertyBindingResult(new Object(), "jobRequest");
        bindingResult.addError(new FieldError("jobRequest", "name", "must not be blank"));
        bindingResult.addError(new FieldError("jobRequest", "durationMs", "must be positive"));
        MethodArgumentNotValidException ex =
                new MethodArgumentNotValidException(null, bindingResult);

        ResponseEntity<Map<String, Object>> response = handler.handleValidation(ex);

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        @SuppressWarnings("unchecked")
        Map<String, Object> body = response.getBody();
        assertThat(body).containsEntry("error", "validation failed");
        @SuppressWarnings("unchecked")
        Map<String, String> fields = (Map<String, String>) body.get("fields");
        assertThat(fields).containsEntry("name", "must not be blank")
                .containsEntry("durationMs", "must be positive");
    }

    @Test
    void illegalArgumentReturns400WithTheMessage() {
        ResponseEntity<Map<String, Object>> response =
                handler.handleIllegalArgument(new IllegalArgumentException("unknown scheduler: nope"));

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(response.getBody()).containsEntry("error", "unknown scheduler: nope");
    }

    @Test
    void unexpectedExceptionReturns500WithInternalErrorBody() {
        ResponseEntity<Map<String, Object>> response =
                handler.handleGeneric(new IllegalStateException("boom"));

        assertThat(response.getStatusCode().value()).isEqualTo(500);
        assertThat(response.getBody()).containsEntry("error", "internal server error: boom");
    }
}