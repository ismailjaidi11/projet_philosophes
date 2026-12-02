package com.example.supervisor_service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// Partie 2 : jeu de tests qui montre les failles de la version naïve
class NaiveForkServiceTest {

    @Test
    void fonctionnementNormal() {
        NaiveForkService service = new NaiveForkService(new ForkTable(5));
        assertTrue(service.available(0));
        assertTrue(service.take(0));
        assertFalse(service.available(0));
        assertFalse(service.take(0));
        service.release(0);
        assertTrue(service.available(0));
    }

    // Faille 1 : interblocage. Chacun prend sa fourchette gauche, plus personne ne peut prendre la droite.
    @Test
    void faille_interblocage() {
        NaiveForkService service = new NaiveForkService(new ForkTable(5));
        for (int i = 0; i < 5; i++) {
            service.take(i);
        }
        for (int i = 0; i < 5; i++) {
            int right = (i + 1) % 5;
            assertFalse(service.available(right), "P" + i + " attend sa fourchette droite pour toujours");
        }
    }

    // Faille 2 : "vérifier" puis "prendre" n'est pas atomique : 2 philosophes obtiennent la même fourchette.
    @Test
    void faille_memeFourchetteDonneeDeuxFois() throws InterruptedException {
        NaiveForkService service = new NaiveForkService(new ForkTable(5));
        boolean[] result = new boolean[2];
        Thread t1 = new Thread(() -> result[0] = service.take(0));
        Thread t2 = new Thread(() -> result[1] = service.take(0));
        t1.start();
        t2.start();
        t1.join();
        t2.join();

        assertTrue(result[0]);
        assertTrue(result[1]);   // les deux ont la fourchette 0 !
    }

    // Faille 3 (non testée) : le superviseur ne vérifie pas qui libère une fourchette.
}
