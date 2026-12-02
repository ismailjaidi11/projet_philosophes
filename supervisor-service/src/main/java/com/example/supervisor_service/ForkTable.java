package com.example.supervisor_service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

// Table des fourchettes : taken[i] = true si la fourchette i est prise
@Component
public class ForkTable {

    private final boolean[] taken;

    public ForkTable(@Value("${supervisor.forks}") int numberOfForks) {
        this.taken = new boolean[numberOfForks];
    }

    public boolean isFree(int fork) {
        return !taken[fork];
    }

    public void take(int fork) {
        pause();
        taken[fork] = true;
    }

    public void free(int fork) {
        taken[fork] = false;
    }

    // Simule le temps d'écriture : rend la race condition visible dans les tests
    private void pause() {
        try {
            Thread.sleep(50);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
