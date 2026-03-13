package com.ridedispatch.exception;

/**
 * Thrown when dispatch matching fails after all retry attempts.
 */
public class DispatchFailedException extends RuntimeException {

    public DispatchFailedException(String message) {
        super(message);
    }

    public DispatchFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
