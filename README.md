# Le dîner des philosophes en microservices

Projet pédagogique

**Auteurs :**

- MOUTTALAPANE Martial
- JAIDI Ismail

---

## 1. Présentation

On modélise le problème classique du dîner des philosophes avec des microservices **Spring Boot** qui communiquent par **HTTP**. Chaque philosophe exécute en boucle le cycle :

```
Penser ──► Avoir faim ──► Manger ──► Penser
```

Le projet progresse en trois étapes, de la version sans contrainte jusqu'à l'exclusion mutuelle avec verrou :

| Partie | Contenu | Services concernés |
|--------|---------|--------------------|
| 1 | Philosophes « gâtés » : aucune ressource partagée | `philosopher-service`, `monitor-service` |
| 2 | Philosophes sous la supervision d'un superviseur (version naïve) | `philosopher-supervised-service` (mode `naive`), `supervisor-service` |
| 3.1 | Demande des deux fourchettes en même temps, **sans verrou** | mode `both` |
| 3.2 | Même demande, **avec verrou** (section critique) | mode `locked` |

## 2. Architecture

```
                    ┌────────────────┐
                    │ eureka-server  │  :8761  (annuaire de services)
                    └───────▲────────┘
                            │ enregistrement / découverte
      ┌─────────────────────┼──────────────────────┐
      │                     │                      │
┌─────┴────────┐   ┌────────┴────────┐   ┌─────────┴──────────┐
│ monitor-     │◄──│ philosopher-    │   │ supervisor-service │ :8091
│ service :8090│   │ service :808x   │   │ (fourchettes)      │
│ (dashboard)  │   │ (partie 1)      │   └─────────▲──────────┘
│              │◄──┤                 │             │
│              │   │ philosopher-    │─────────────┘
│              │◄──│ supervised-     │
└──────────────┘   │ service :810x   │
                   │ (parties 2 et 3)│
                   └─────────────────┘
```

| Module | Port par défaut | Rôle |
|--------|-----------------|------|
| `eureka-server` | 8761 | Annuaire Eureka : les services se trouvent par leur nom (`monitor-service`, `supervisor-service`) sans connaître les adresses |
| `monitor-service` | 8090 | Reçoit les événements des philosophes, expose l'historique, l'état courant et un tableau de bord web |
| `philosopher-service` | 8081 | Philosophe « gâté » (partie 1) : pense et mange sans jamais attendre |
| `supervisor-service` | 8091 | Gère l'état des 5 fourchettes (parties 2, 3.1 et 3.2) |
| `philosopher-supervised-service` | 8100 | Philosophe qui demande ses fourchettes au superviseur (parties 2, 3.1 et 3.2) |

## 3. Ce qui a été réalisé

### Partie 1 – Philosophes gâtés

- N instances indépendantes de `philosopher-service`, chacune identifiée par `philosopher.id`.
- Durées de réflexion et de repas **aléatoires** (entre 1 et 3 secondes).
- Aucune ressource partagée : les philosophes mangent simultanément.
- À chaque changement d'état, le philosophe envoie un événement `HUNGRY`, `EATING` ou `DONE` au `monitor-service` (`POST /events`). Le monitor est retrouvé via Eureka.
- Chaque événement porte une **horloge logique locale** au philosophe (compteur incrémenté à chaque événement émis), ce qui permet au moniteur de reconstruire l'historique d'un philosophe.
- Le `monitor-service` fournit :
  - `GET /events` : tous les événements reçus ;
  - `GET /events/{id}` : historique d'un philosophe, trié par horloge logique ;
  - `GET /state` : état courant de chaque philosophe ;
  - un **tableau de bord** à l'adresse <http://localhost:8090> (rafraîchi chaque seconde) : jaune = a faim, vert = mange, bleu = pense.

### Partie 2 – Superviseur, version naïve

Le `supervisor-service` ne fait aucun contrôle global : il attribue une fourchette si elle est libre et accepte sa libération.

Le philosophe (mode `naive`) procède ainsi :

1. il interroge le superviseur pour savoir si sa fourchette gauche est disponible (`GET /forks/{id}/available`), puis la demande (`POST /forks/{id}/take`) ;
2. il attend 500 ms (le temps que ses voisins prennent aussi leur fourchette), puis fait de même avec la fourchette droite ;
3. à la fin du repas, il libère chaque fourchette séparément (`POST /forks/{id}/release`).

**Failles recensées par le jeu de tests** (`NaiveForkServiceTest`) :

| Faille | Explication | Test |
|--------|-------------|------|
| Interblocage | Si chaque philosophe prend sa fourchette gauche, personne ne peut prendre la droite : attente éternelle | `faille_interblocage` |
| Fourchette donnée deux fois | « Vérifier » puis « prendre » n'est pas atomique : deux requêtes simultanées obtiennent la même fourchette | `faille_memeFourchetteDonneeDeuxFois` |
| Libération non contrôlée | Le superviseur ne vérifie pas qui libère une fourchette | (identifiée, non testée) |

Un test supplémentaire (`fonctionnementNormal`) vérifie le comportement nominal.

### Partie 3.1 – Section critique sans verrou

Le philosophe (mode `both`) demande ses **deux fourchettes en une seule requête** (`POST /both/acquire?left=i&right=j`). Le superviseur vérifie que les deux sont libres, puis les réserve.

Cette opération n'est pas atomique : plusieurs requêtes sont traitées en parallèle par des threads différents. Deux philosophes voisins peuvent donc passer le test « les deux fourchettes sont libres » avant que l'un d'eux ait réservé la fourchette partagée. Pour rendre cette *race condition* reproductible, `ForkTable.take()` simule un temps d'écriture de 50 ms.

### Partie 3.2 – Section critique avec verrou

Le mode `locked` utilise `POST /both/acquire-locked`. La méthode `acquireLocked` est `synchronized` : un seul thread à la fois exécute la séquence « vérifier F_i et F_{i+1} → réserver les deux ou refuser ». La libération (`release`) est également `synchronized`.

Si les fourchettes ne sont pas libres, le superviseur répond `409 Conflict` et le philosophe réessaie après 200 ms.

Résultat : une fourchette n'est jamais attribuée à deux philosophes simultanément, et comme les deux fourchettes sont prises ensemble, le scénario d'interblocage de la partie 2 (chacun tient une fourchette et attend l'autre) ne peut plus se produire.

## 4. Prérequis

- **Java 21**
- Maven n'est pas nécessaire : chaque module contient son *Maven Wrapper* (`mvnw` / `mvnw.cmd`).
- Les ports 8761, 8090, 8091, 8081 et 8100 doivent être libres.

## 5. Lancer le projet

Chaque service se lance dans **son propre terminal**, depuis la racine du projet. Sous Windows, remplacer `./mvnw` par `mvnw.cmd`.

> **Ordre de démarrage :** toujours lancer `eureka-server` en premier, puis `monitor-service`, puis le reste. Attendre quelques secondes l'enregistrement des services dans Eureka (<http://localhost:8761>).

### 5.1 Services communs

```bash
# Terminal 1 – annuaire
cd eureka-server && ./mvnw spring-boot:run

# Terminal 2 – moniteur
cd monitor-service && ./mvnw spring-boot:run
```

Tableau de bord : <http://localhost:8090>

### 5.2 Partie 1 – Philosophes gâtés

Lancer plusieurs instances, chacune avec un `id` et un port différents :

```bash
cd philosopher-service
./mvnw spring-boot:run -Dspring-boot.run.arguments="--philosopher.id=1 --server.port=8081"
./mvnw spring-boot:run -Dspring-boot.run.arguments="--philosopher.id=2 --server.port=8082"
./mvnw spring-boot:run -Dspring-boot.run.arguments="--philosopher.id=3 --server.port=8083"
```

(une commande par terminal). Sur le tableau de bord, plusieurs philosophes peuvent être « Mange » en même temps.

### 5.3 Parties 2, 3.1 et 3.2 – Philosophes supervisés

Lancer le superviseur (5 fourchettes par défaut) :

```bash
# Terminal 3
cd supervisor-service && ./mvnw spring-boot:run
```

Puis lancer **5 philosophes** (ids 0 à 4, ports distincts). Le mode se choisit avec `philosopher.mode` :

| Mode | Partie | Comportement |
|------|--------|--------------|
| `naive` (défaut) | 2 | Une fourchette à la fois, sans contrôle |
| `both` | 3.1 | Deux fourchettes en une requête, **sans verrou** |
| `locked` | 3.2 | Deux fourchettes en une requête, **avec verrou** |

Exemple en mode `locked` (une commande par terminal, en changeant `id` et `port` ; `philosopher.count` doit rester égal à 5) :

```bash
cd philosopher-supervised-service
./mvnw spring-boot:run -Dspring-boot.run.arguments="--philosopher.id=0 --server.port=8100 --philosopher.mode=locked"
./mvnw spring-boot:run -Dspring-boot.run.arguments="--philosopher.id=1 --server.port=8101 --philosopher.mode=locked"
./mvnw spring-boot:run -Dspring-boot.run.arguments="--philosopher.id=2 --server.port=8102 --philosopher.mode=locked"
./mvnw spring-boot:run -Dspring-boot.run.arguments="--philosopher.id=3 --server.port=8103 --philosopher.mode=locked"
./mvnw spring-boot:run -Dspring-boot.run.arguments="--philosopher.id=4 --server.port=8104 --philosopher.mode=locked"
```

Le philosophe `i` utilise les fourchettes `i` (gauche) et `(i+1) mod 5` (droite).

**À observer :**

- **`naive`** : au bout de quelques cycles, tous les philosophes se retrouvent « A faim » pour toujours (interblocage).
- **`both`** : deux philosophes voisins peuvent apparaître « Mange » en même temps avec la même fourchette (violation de l'exclusion mutuelle).
- **`locked`** : deux voisins ne mangent jamais simultanément et le système ne se bloque pas.

Les traces sont visibles dans la console de chaque philosophe et via `GET http://localhost:8090/events`.

> Pour changer de mode, arrêter tous les philosophes supervisés et le superviseur (l'état des fourchettes est en mémoire), puis relancer.

## 6. Tests

Les tests se trouvent dans `supervisor-service` :

```bash
cd supervisor-service
./mvnw test
```

| Classe | Ce qu'elle vérifie |
|--------|--------------------|
| `NaiveForkServiceTest` | Fonctionnement normal, puis les failles de la version naïve (interblocage, fourchette attribuée deux fois) |
| `BothForksServiceTest` | Sans verrou : deux philosophes voisins obtiennent la même fourchette. Avec verrou : un seul des deux l'obtient, et le voisin peut manger après la libération |

Les tests qui démontrent une faille (`faille_*` et `sansVerrou_*`) **passent quand la faille est bien reproduite** : ils documentent le défaut au lieu de le corriger.

## 7. Structure du dépôt

```
.
├── eureka-server/                    # Annuaire de services
├── monitor-service/                  # Moniteur + tableau de bord (static/index.html)
├── philosopher-service/              # Partie 1
├── philosopher-supervised-service/   # Parties 2, 3.1, 3.2 (client du superviseur)
└── supervisor-service/               # Gestion des fourchettes + tests
```

## 8. Technologies

Java 21 · Spring Boot · Spring Cloud Netflix Eureka · Spring `RestClient` · JUnit 5 · Maven
