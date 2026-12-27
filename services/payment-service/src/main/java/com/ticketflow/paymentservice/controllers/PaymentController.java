package com.ticketflow.paymentservice.controllers;

import com.ticketflow.paymentservice.dto.PageResponse;
import com.ticketflow.paymentservice.dto.PaymentResponse;
import com.ticketflow.paymentservice.dto.SimulateRequest;
import com.ticketflow.paymentservice.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<PaymentResponse> list(
            @RequestParam(required = false) Long bookingId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.list(bookingId, page, size).map(PaymentResponse::from));
    }

    @GetMapping("/{id}")
    public PaymentResponse get(@PathVariable Long id) {
        return PaymentResponse.from(service.get(id));
    }

    @GetMapping("/booking/{bookingId}")
    public PaymentResponse getByBooking(@PathVariable Long bookingId) {
        return PaymentResponse.from(service.getByBookingId(bookingId));
    }

    /** Demo environments only: 403 when ticketflow.payment.simulation-enabled=false. */
    @PostMapping("/{id}/simulate")
    public PaymentResponse simulate(
            @PathVariable Long id,
            @Valid @RequestBody SimulateRequest request,
            @RequestHeader(name = "X-Correlation-Id", required = false) String correlationId) {
        return PaymentResponse.from(service.simulate(id, request.scenario(), correlationId));
    }

    @PostMapping("/{id}/refund")
    public PaymentResponse refund(
            @PathVariable Long id,
            @RequestHeader(name = "X-Correlation-Id", required = false) String correlationId) {
        return PaymentResponse.from(service.refund(id, correlationId));
    }
}
