package com.ticketflow.paymentservice.exceptions;

public class PaymentRuleException extends RuntimeException {
    public PaymentRuleException(String message) {
        super(message);
    }
}
