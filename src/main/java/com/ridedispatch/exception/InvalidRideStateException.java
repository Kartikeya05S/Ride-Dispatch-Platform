package com.ridedispatch.exception;

/**
 * Thrown when a ride operation is attempted in an invalid state.
 */
public class InvalidRideStateException extends RuntimeException {

    public InvalidRideStateException(String message) {
        super(message);
    }
}
