package com.example.philosopher_supervised_service;

import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.cloud.client.circuitbreaker.CircuitBreakerFactory;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.util.List;

// Appels HTTP vers le supervisor-service, protégés par un circuit breaker
@Component
public class SupervisorClient {

    private final DiscoveryClient discoveryClient;
    private final RestClient restClient = RestClient.create();
    private final CircuitBreaker circuitBreaker;

    public SupervisorClient(DiscoveryClient discoveryClient, CircuitBreakerFactory<?, ?> factory) {
        this.discoveryClient = discoveryClient;
        this.circuitBreaker = factory.create("supervisor");
    }

    // ---- Partie 2 : une fourchette à la fois ----

    public boolean available(int fork) {
        return circuitBreaker.run(
                () -> Boolean.TRUE.equals(restClient.get()
                        .uri(uri() + "/forks/" + fork + "/available")
                        .retrieve()
                        .body(Boolean.class)),
                error -> fallback("available " + fork, error));
    }

    public boolean take(int fork) {
        return post("/forks/" + fork + "/take");
    }

    public void release(int fork) {
        post("/forks/" + fork + "/release");
    }

    // ---- Partie 3 : les deux fourchettes d'un coup ----

    public boolean acquire(int left, int right, boolean withLock) {
        String path = withLock ? "/both/acquire-locked" : "/both/acquire";
        return post(path + "?left=" + left + "&right=" + right);
    }

    public void releaseBoth(int left, int right) {
        post("/both/release?left=" + left + "&right=" + right);
    }

    // true si le superviseur accepte, false s'il refuse (409) ou en cas de panne (fallback)
    private boolean post(String path) {
        return circuitBreaker.run(() -> {
            try {
                restClient.post().uri(uri() + path).retrieve().toBodilessEntity();
                return true;
            } catch (HttpClientErrorException.Conflict e) {
                return false; // fourchette occupée : refus normal, pas une panne
            }
        }, error -> fallback(path, error));
    }

    // Fallback : on considère que la demande a échoué, le philosophe réessaiera plus tard
    private boolean fallback(String action, Throwable error) {
        System.out.println("[fallback superviseur] " + action + " -> "
                + error.getClass().getSimpleName());
        return false;
    }

    private String uri() {
        List<ServiceInstance> instances = discoveryClient.getInstances("supervisor-service");
        if (instances.isEmpty()) {
            throw new IllegalStateException("supervisor-service absent d'Eureka");
        }
        return instances.get(0).getUri().toString();
    }
}