package com.ticketflow.customerservice.exceptions;

public class CustomerStateException extends RuntimeException {
    public CustomerStateException(String message) {
        super(message);
    }
}
