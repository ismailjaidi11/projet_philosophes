package com.example.supervisor_service;

import org.springframework.stereotype.Service;

// Partie 2 : le superviseur donne et reprend une fourchette, sans aucun autre contrôle
@Service
public class NaiveForkService {

    private final ForkTable table;

    public NaiveForkService(ForkTable table) {
        this.table = table;
    }

    public boolean available(int fork) {
        return table.isFree(fork);
    }

    public boolean take(int fork) {
        if (!table.isFree(fork)) {
            return false;
        }
        table.take(fork);
        return true;
    }

    public void release(int fork) {
        table.free(fork);
    }
}
