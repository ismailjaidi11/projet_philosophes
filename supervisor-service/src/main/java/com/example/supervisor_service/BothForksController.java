package com.example.supervisor_service;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/both")
public class BothForksController {

    private final BothForksService service;

    public BothForksController(BothForksService service) {
        this.service = service;
    }

    // partie 3.1 (sans verrou)
    @PostMapping("/acquire")
    public ResponseEntity<Void> acquire(@RequestParam int left, @RequestParam int right) {
        return answer(service.acquire(left, right));
    }

    // partie 3.2 (avec verrou)
    @PostMapping("/acquire-locked")
    public ResponseEntity<Void> acquireLocked(@RequestParam int left, @RequestParam int right) {
        return answer(service.acquireLocked(left, right));
    }

    @PostMapping("/release")
    public void release(@RequestParam int left, @RequestParam int right) {
        service.release(left, right);
    }

    private ResponseEntity<Void> answer(boolean ok) {
        return ok ? ResponseEntity.ok().build() : ResponseEntity.status(409).build();
    }
}
