### Planning Oral (7 min 30)

**0:00 – 0:30 (30s) — Intro & Pitch (Aurélien)**

* **Accroche :** NNLS (*Not Live Share*), édition collaborative de fichiers texte en terminal via des salles virtuelles (rethink en REPL).
* **Plan :** démo live immédiate, puis tour d'horizon de l'architecture, protocole, concurrence et pipeline CI/CD.

**0:30 – 3:00 (2m30) — Démo Live (Eliott PRES, Shanshe AUTRE, Aurélien décrit en +)**

- LES DEUX : lancement du jar client. Préciser que instance publique qui tourne sur portainer (docker compose) et que on s'y coonnecte via l'IP
- PRES : help
- PRES : creation de room
- AUTRE: se connecte avec le code
- PRES : modificationl, diff et push
- AUTRE: pull, modif et push
- PRES : PULL (on prend la version du remote)
- PRES : Montre le fichier modifié par AUTRE
- PRES : LEAVE (préciser que la room continue à vivre. Backlog)
- PRES : QUIT (On quit le REPL)


**3:00 – 3:45 (45s) — Tour d'horizon de l'architecture (Shanshe)**

* Présentation du diagramme global des composants (`global-components-diag`).
* **Serveur :** `ServerSession` agit comme une machine à états pure, isolée des sockets.
* **Client :** `ClientRepl` séparé du transport réseau (`ClientTransport`) et de la gestion locale (`LocalState`).

**3:45 – 5:00 (1m15) — Protocole NNLSP & Choix techniques (Aurélien)**

* **Transport :** TCP port `4242` en `UTF-8` pour garantir l'ordre des patches et détecter proprement les coupures (`EOF` vs `QUIT`).
* **Framing :** 1 requête/réponse = 1 ligne (`\n`), avec payload encapsulé dans un tableau JSON compact sur une seule ligne.
* **Diffs & Conflits :** envoi uniquement des deltas (`INSERT`, `DELETE`, `CHANGE`) via `DiffEngine` + contrôle optimiste SHA-256 et codes d'erreur (`ERROR 1` à `5`, notamment `ERROR 4` pour le rebase).

**5:00 – 6:00 (1m00) — Concurrence (Shanshe)**

* **Modèle serveur :** `TcpServer` avec **Virtual Threads** Java 25 (`newVirtualThreadPerTaskExecutor()`), un thread léger par client.
* **Cycle de vie :** `ClientHandler` gère les flux en `try-with-resources` et délègue chaque ligne à `ServerSession`.
* **État partagé :**
* `RoomManager` : `ConcurrentHashMap` + `putIfAbsent` pour éviter toute collision sur les codes à 5 caractères (sans `0`/`O`).
* `Room` : verrou `synchronized` sur `applyPatch` et `getState` pour garantir qu'un seul `PUSH` gagne en cas de conflit.

**6:00 – 7:30 (1m30) — Découplage, Tests & CI/CD Docker (Eliott)**

* **Découplage pour la testabilité :** interfaces `RoomRegistry`/`SyncRoom` côté serveur et `ClientTransport` côté client permettant d'injecter des mocks en mémoire.
* **Tests unitaires :** **65 tests JUnit 5** rapides et 100 % hors réseau (`ServerSessionTest`, `ClientReplTest`, et validation de concurrence sur `RoomTest`).
* **Pipeline GitHub Actions (`ci.yml`) :**
* Job `test` bloquant (`mvn clean package` + exécution des 65 tests).
* Build Docker multi-arch (`linux/amd64` et `linux/arm64`) sur un runtime léger **JRE 25**.
* Publication automatique sur `ghcr.io/neliott/nnls` (utilisé pour le déploiement Portainer).