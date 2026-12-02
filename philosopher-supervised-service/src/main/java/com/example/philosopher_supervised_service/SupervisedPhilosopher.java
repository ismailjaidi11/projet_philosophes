package com.example.philosopher_supervised_service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

// Philosophe qui demande ses fourchettes au superviseur : penser -> faim -> manger -> penser
@Component
public class SupervisedPhilosopher {

    private final int id;
    private final int count;
    private final String mode;
    private final MonitorClient monitor;
    private final SupervisorClient supervisor;
    private final AtomicLong clock = new AtomicLong(0);
    private final Random random = new Random();

    public SupervisedPhilosopher(@Value("${philosopher.id}") int id,
                                 @Value("${philosopher.count}") int count,
                                 @Value("${philosopher.mode}") String mode,
                                 MonitorClient monitor,
                                 SupervisorClient supervisor) {
        this.id = id;
        this.count = count;
        this.mode = mode;
        this.monitor = monitor;
        this.supervisor = supervisor;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        new Thread(this::live, "philosopher-" + id).start();
    }

    private void live() {
        int left = id;
        int right = (id + 1) % count;
        try {
            while (true) {
                Thread.sleep(1000 + random.nextInt(2000)); // penser
                send(EventType.HUNGRY);
                getForks(left, right);
                send(EventType.EATING);
                Thread.sleep(1000 + random.nextInt(2000)); // manger
                send(EventType.DONE);
                putForks(left, right);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void getForks(int left, int right) throws InterruptedException {
        if (mode.equals("naive")) {
            takeOne(left);
            Thread.sleep(500); // le temps que les voisins prennent leur fourchette
            takeOne(right);
        } else {
            boolean withLock = mode.equals("locked");
            while (!supervisor.acquire(left, right, withLock)) {
                Thread.sleep(200);
            }
        }
    }

    private void putForks(int left, int right) {
        if (mode.equals("naive")) {
            supervisor.release(left);
            supervisor.release(right);
        } else {
            supervisor.releaseBoth(left, right);
        }
    }

    // Partie 2 : demander si la fourchette est disponible, puis la demander
    private void takeOne(int fork) throws InterruptedException {
        while (!(supervisor.available(fork) && supervisor.take(fork))) {
            Thread.sleep(200);
        }
    }

    private void send(EventType type) {
        monitor.send(new Event(id, type, clock.incrementAndGet()));
        System.out.println("P" + id + " -> " + type);
    }
}
