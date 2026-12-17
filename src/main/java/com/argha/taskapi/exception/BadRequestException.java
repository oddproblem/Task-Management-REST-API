package com.argha.taskapi.exception;

/** The caller sent something invalid. The message is shown to the client, so keep internals out of it. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
