package com.example.philosopher_supervised_service;

import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

// Envoie les événements au monitor-service (comme en partie 1)
@Component
public class MonitorClient {

    private final DiscoveryClient discoveryClient;
    private final RestClient restClient = RestClient.create();

    public MonitorClient(DiscoveryClient discoveryClient) {
        this.discoveryClient = discoveryClient;
    }

    public void send(Event event) {
        try {
            String uri = discoveryClient.getInstances("monitor-service").get(0).getUri().toString();
            restClient.post()
                    .uri(uri + "/events")
                    .body(event)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception e) {
            System.out.println("monitor injoignable, événement perdu : " + event);
        }
    }
}
