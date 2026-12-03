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

- **Docker** et **Docker Compose** (`docker compose version`). Java et Maven ne sont pas nécessaires pour lancer le projet.
- Les ports 8761, 8090 et 8091 doivent être libres.
- Java 21 n'est utile que pour lancer les tests (section 6).

## 5. Lancer le projet

Toutes les commandes se lancent depuis la racine du projet (là où se trouve `docker-compose.yml`). Un seul terminal suffit. Le premier lancement compile les modules et prend quelques minutes.

Tableau de bord : <http://localhost:8090> · Eureka : <http://localhost:8761>

### 5.1 Partie 1 – Philosophes gâtés

```bash
docker compose --profile part1 up --build
```

Cette commande démarre Eureka, le moniteur et 3 philosophes. Sur le tableau de bord, plusieurs philosophes peuvent être « Mange » en même temps.

### 5.2 Parties 2, 3.1 et 3.2 – Philosophes supervisés

Une seule commande démarre Eureka, le moniteur, le superviseur et les **5 philosophes** (ids 0 à 4). Le mode se choisit avec la variable `MODE` :

| Mode | Partie | Comportement | Commande |
|------|--------|--------------|----------|
| `naive` | 2 | Une fourchette à la fois, sans contrôle | `MODE=naive docker compose --profile part2 up --build` |
| `both` | 3.1 | Deux fourchettes en une requête, **sans verrou** | `MODE=both docker compose --profile part2 up --build` |
| `locked` (défaut) | 3.2 | Deux fourchettes en une requête, **avec verrou** | `MODE=locked docker compose --profile part2 up --build` |

Le philosophe `i` utilise les fourchettes `i` (gauche) et `(i+1) mod 5` (droite).

**À observer :**

- **`naive`** : au bout de quelques cycles, tous les philosophes se retrouvent « A faim » pour toujours (interblocage).
- **`both`** : deux philosophes voisins peuvent apparaître « Mange » en même temps avec la même fourchette (violation de l'exclusion mutuelle).
- **`locked`** : deux voisins ne mangent jamais simultanément et le système ne se bloque pas.

Les traces sont visibles avec `docker compose logs -f` et via `GET http://localhost:8090/events`.

### 5.3 Arrêt

```bash
docker compose --profile part1 --profile part2 down
```

> Pour changer de mode ou de partie, toujours faire un `down` avant de relancer (l'état des fourchettes est en mémoire).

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

Java 21 · Spring Boot · Spring Cloud Netflix Eureka · Spring `RestClient` · JUnit 5 · Docker · Maven
