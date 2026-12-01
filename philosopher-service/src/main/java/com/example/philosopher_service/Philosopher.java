package com.example.philosopher_service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class Philosopher {

    private final int id;
    private final DiscoveryClient discoveryClient;
    private final RestClient restClient = RestClient.create();
    private final AtomicLong clock = new AtomicLong(0);
    private final Random random = new Random();

    public Philosopher(@Value("${philosopher.id}") int id, DiscoveryClient discoveryClient) {
        this.id = id;
        this.discoveryClient = discoveryClient;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        new Thread(this::live, "philosopher-" + id).start();
    }

    private void live() {
        while (true) {
            try {
                Thread.sleep(1000 + random.nextInt(2000)); // penser
                send(EventType.HUNGRY);
                send(EventType.EATING);
                Thread.sleep(1000 + random.nextInt(2000)); // manger
                send(EventType.DONE);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void send(EventType type) {
        long t = clock.incrementAndGet();
        List<ServiceInstance> monitors = discoveryClient.getInstances("monitor-service");
        if (monitors.isEmpty()) {
            System.out.println("P" + id + " : monitor introuvable dans Eureka, événement " + type + " perdu");
            return;
        }
        try {
            restClient.post()
                    .uri(monitors.get(0).getUri() + "/events")
                    .body(new Event(id, type, t))
                    .retrieve()
                    .toBodilessEntity();
            System.out.println("P" + id + " -> " + type + " (clock=" + t + ")");
        } catch (Exception e) {
            System.out.println("P" + id + " : monitor injoignable, " + e.getMessage());
        }
    }
}
