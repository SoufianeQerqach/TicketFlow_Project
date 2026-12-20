package com.ticketflow.notificationservice.clients;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "customer-service", url = "${ticketflow.clients.customer-service.url:}")
public interface CustomerClient {

    @GetMapping("/api/v1/customers/{id}")
    CustomerView get(@PathVariable("id") Long id);
}
