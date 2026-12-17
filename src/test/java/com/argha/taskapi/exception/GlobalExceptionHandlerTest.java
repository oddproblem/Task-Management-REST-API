package com.argha.taskapi.exception;

import com.argha.taskapi.dto.ErrorResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void unexpectedRuntimeException_is500_andHidesTheMessage() {
        ResponseEntity<ErrorResponse> response = handler.handleGeneral(
                new IllegalStateException("password=hunter2 in table users"),
                new MockHttpServletRequest("GET", "/tasks"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("An unexpected error occurred", response.getBody().getMessage());
    }
}
