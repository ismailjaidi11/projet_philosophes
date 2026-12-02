package com.example.supervisor_service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// P0 veut les fourchettes 0 et 1, P1 veut les fourchettes 1 et 2 : la fourchette 1 est partagée
class BothForksServiceTest {

    // 3.1 : sans verrou, les deux obtiennent la fourchette 1
    @Test
    void sansVerrou_lesDeuxPhilosophesMangent() throws InterruptedException {
        BothForksService service = new BothForksService(new ForkTable(5));
        boolean[] result = new boolean[2];
        Thread t1 = new Thread(() -> result[0] = service.acquire(0, 1));
        Thread t2 = new Thread(() -> result[1] = service.acquire(1, 2));
        t1.start();
        t2.start();
        t1.join();
        t2.join();

        assertTrue(result[0]);
        assertTrue(result[1]);   // faille : la fourchette 1 est utilisée par les deux
    }

    // 3.2 : avec verrou, un seul des deux obtient les fourchettes
    @Test
    void avecVerrou_unSeulPhilosopheMange() throws InterruptedException {
        BothForksService service = new BothForksService(new ForkTable(5));
        boolean[] result = new boolean[2];
        Thread t1 = new Thread(() -> result[0] = service.acquireLocked(0, 1));
        Thread t2 = new Thread(() -> result[1] = service.acquireLocked(1, 2));
        t1.start();
        t2.start();
        t1.join();
        t2.join();

        assertTrue(result[0] ^ result[1]);   // exactement un vrai
    }

    @Test
    void avecVerrou_apresLiberationLeVoisinPeutManger() {
        BothForksService service = new BothForksService(new ForkTable(5));
        assertTrue(service.acquireLocked(0, 1));
        assertFalse(service.acquireLocked(1, 2));
        service.release(0, 1);
        assertTrue(service.acquireLocked(1, 2));
    }
}
