package com.example.supervisor_service;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/forks")
public class NaiveController {

    private final NaiveForkService service;

    public NaiveController(NaiveForkService service) {
        this.service = service;
    }

    @GetMapping("/{id}/available")
    public boolean available(@PathVariable int id) {
        return service.available(id);
    }

    @PostMapping("/{id}/take")
    public ResponseEntity<Void> take(@PathVariable int id) {
        return service.take(id) ? ResponseEntity.ok().build() : ResponseEntity.status(409).build();
    }

    @PostMapping("/{id}/release")
    public void release(@PathVariable int id) {
        service.release(id);
    }
}
