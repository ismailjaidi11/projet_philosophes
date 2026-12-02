package com.example.philosopher_supervised_service;

import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

// Appels HTTP vers le supervisor-service
@Component
public class SupervisorClient {

    private final DiscoveryClient discoveryClient;
    private final RestClient restClient = RestClient.create();

    public SupervisorClient(DiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    // ---- Partie 2 : une fourchette à la fois ----

    public boolean available(int fork) {
        try {
            return Boolean.TRUE.equals(restClient.get()
                    .uri(uri() + "/forks/" + fork + "/available")
                    .retrieve()
                    .body(Boolean.class));
        } catch (Exception e) {
            System.out.println("superviseur injoignable");
            return false;
        }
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

    // true si le superviseur accepte, false s'il refuse (409) ou est injoignable
    private boolean post(String path) {
        try {
            restClient.post().uri(uri() + path).retrieve().toBodilessEntity();
            return true;
        } catch (HttpClientErrorException.Conflict e) {
            return false;
        } catch (Exception e) {
            System.out.println("superviseur injoignable");
            return false;
        }
    }

    private String uri() {
        return discoveryClient.getInstances("supervisor-service").get(0).getUri().toString();
    }
}
