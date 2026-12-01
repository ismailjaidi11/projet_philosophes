package com.example.monitor_service;

import org.springframework.web.bind.annotation.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@RestController
public class EventController {

    private final List<Event> events = new CopyOnWriteArrayList<>();
    private final Map<Integer, EventType> state = new ConcurrentHashMap<>();

    @PostMapping("/events")
    public void receive(@RequestBody Event event) {
        events.add(event);
        state.put(event.philosopherId(), event.type());
    }

    @GetMapping("/events")
    public List<Event> getAll() {
        return events;
    }

    // historique d'un philosophe, trié par horloge logique
    @GetMapping("/events/{id}")
    public List<Event> history(@PathVariable int id) {
        return events.stream()
                .filter(e -> e.philosopherId() == id)
                .sorted(Comparator.comparingLong(Event::clock))
                .toList();
    }

    // état actuel de chaque philosophe
    @GetMapping("/state")
    public Map<Integer, EventType> state() {
        return new TreeMap<>(state);
    }
}
