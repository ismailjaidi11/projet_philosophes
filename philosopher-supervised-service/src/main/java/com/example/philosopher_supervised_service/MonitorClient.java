package com.example.philosopher_supervised_service;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.List;

// Envoie les événements au monitor-service, protégé par un circuit breaker
@Component
public class MonitorClient {

    private final DiscoveryClient discoveryClient;
    private final RestClient restClient = RestClient.create();
    private final CircuitBreaker circuitBreaker;

    public MonitorClient(DiscoveryClient discoveryClient, CircuitBreakerFactory<?, ?> factory) {
        this.discoveryClient = discoveryClient;
        this.circuitBreaker = factory.create("monitor");
    }

    public void send(Event event) {
        circuitBreaker.run(
                () -> { post(event); return null; },                 // l'appel normal
                error -> { fallback(event, error); return null; }    // le fallback
        );
    }

    private void post(Event event) {
        List<ServiceInstance> monitors = discoveryClient.getInstances("monitor-service");
        if (monitors.isEmpty()) {
            throw new IllegalStateException("monitor-service absent d'Eureka");
        }
        restClient.post()
                .uri(monitors.get(0).getUri() + "/events")
                .body(event)
                .retrieve()
                .toBodilessEntity();
    }

    // Fallback : le philosophe continue sa vie, seul l'événement est perdu
    private void fallback(Event event, Throwable error) {
        System.out.println("[fallback monitor] " + error.getClass().getSimpleName()
                + " -> événement perdu : " + event);
    }
}