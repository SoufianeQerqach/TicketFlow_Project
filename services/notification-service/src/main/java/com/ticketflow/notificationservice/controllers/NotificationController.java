package com.ticketflow.notificationservice.controllers;

import com.ticketflow.notificationservice.dto.NotificationResponse;
import com.ticketflow.notificationservice.dto.PageResponse;
import com.ticketflow.notificationservice.entities.NotificationStatus;
import com.ticketflow.notificationservice.service.NotificationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.annotation.RestController;

/** Observability of notifications (attempts, failures). Internal: not routed by the public Gateway. */
@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<NotificationResponse> list(
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) NotificationStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(service.list(customerId, status, page, size).map(NotificationResponse::from));
    }

    @RestControllerAdvice
    static class Errors {
        @ExceptionHandler(IllegalArgumentException.class)
        ProblemDetail badRequest(IllegalArgumentException ex) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }
}
