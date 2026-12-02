package com.example.supervisor_service;

import org.springframework.stereotype.Service;

// Partie 3 : le philosophe demande ses deux fourchettes en même temps
@Service
public class BothForksService {

    private final ForkTable table;

    public BothForksService(ForkTable table) {
        this.table = table;
    }

    // 3.1 : SANS verrou. Entre "vérifier" et "réserver", un autre thread peut passer.
    public boolean acquire(int left, int right) {
        if (table.isFree(left) && table.isFree(right)) {
            table.take(left);
            table.take(right);
            return true;
        }
        return false;
    }

    // 3.2 : AVEC verrou. Un seul thread à la fois dans la section critique.
    public synchronized boolean acquireLocked(int left, int right) {
        return acquire(left, right);
    }

    public synchronized void release(int left, int right) {
        table.free(left);
        table.free(right);
    }
}
