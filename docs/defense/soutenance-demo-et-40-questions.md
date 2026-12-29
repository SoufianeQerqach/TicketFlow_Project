# TicketFlow — Guide de Soutenance Universitaire, Scénario de Démo & 42 Questions Jury

## 1. Plan de Présentation Orale (12–15 minutes)

1. **Introduction & Problématique (2 min)** : besoin d'une billetterie en ligne fiable face aux pics de charge (anti-survente), extensible, sécurisée (RBAC/OIDC) et augmentée par un assistant conversationnel sécurisé.
2. **Architecture Microservices & Choix Techniques (3 min)** : Java 21 / Spring Boot 4 / Spring Cloud 2025.1, séparation par domaines métier (6 bases PostgreSQL isolées + Flyway), API Gateway unique, Eureka, Config Server, OpenFeign + Resilience4j, Kafka + Outbox, Keycloak 26, Angular 19.
3. **Points Forts Techniques (3 min)** :
   - Anti-survente atomique (`SeatInventoryRepo.reserve` en une seule requête SQL) + expiration TTL des paniers + idempotence (`Idempotency-Key`).
   - Sécurité en profondeur : JWT Keycloak validé au Gateway ET dans chaque service + protection IDOR (`ownerSub` / `customerSub`).
   - Assistant IA sécurisé via **MCP Tool Server** : le LLM n'a aucun accès réseau direct aux bases ou services, uniquement 4 outils lecture seule allowlistés (FR-018).
4. **Démonstration Live (5 min)** : scénario complet ci-dessous.
5. **Tests, CI/CD, Limites & Perspectives (2 min)** : tests unitaires/intégration/concurrence/IDOR, GitHub Actions CI/CD (11 images Docker + Compose), perspectives (paiement Stripe réel, LLM cloud, observabilité OpenTelemetry).

---

## 2. Scénario de Démonstration Live (15 étapes vérifiées)

1. **Vérifier l'infrastructure** : `docker compose -f infra/docker-compose.yml ps` (15/15 conteneurs `Up (healthy)`).
2. **Montrer Eureka** : http://localhost:8761 (tous les microservices enregistrés) et **Swagger UI** : http://localhost:8082/swagger-ui.html.
3. **Ouvrir l'accueil public** : http://localhost:4200 (catalogue public paginé + filtres, aucun brouillon visible).
4. **Connexion Organisateur** : http://localhost:4200/login → `organizer` / `organizer123`.
5. **Créer & publier un événement** : onglet **Console Gestion** → créer un brouillon → vérifier qu'il est invisible au public (`404`) → cliquer **Publier**.
6. **Afficher l'événement dans le catalogue** : retour sur `/` → ouvrir la fiche événement.
7. **Connexion Client** : déconnexion → login `client` / `client123`.
8. **Réserver des places** : sur la fiche événement, choisir catégorie + quantité → cliquer **Réserver maintenant** (envoie `Idempotency-Key`).
9. **Simuler le paiement** : sur **Mes réservations**, cliquer **Payer (Démo SUCCESS)** → Kafka propage `PaymentSucceeded` → `BookingConfirmed` → `TicketIssued`.
10. **Afficher le billet généré** : sur **Mes billets**, montrer le code de contrôle opaque (`code`) et le statut `ISSUED`.
11. **Liaison Telegram (FR-017)** : sur **Mes billets**, cliquer **Générer un code de liaison** (`TF-XXXX-XXXX`, valable 10 min, usage unique, révocable).
12. **Tester l'Assistant IA (FR-015 & FR-018)** : ouvrir http://localhost:4200/assistant → demander *« Quels événements sont disponibles ? »* (badge `MCP: search_public_events`), puis demander *« Je veux réserver et payer »* (bloqué par le garde-fou FR-018).
13. **Montrer la console Admin & Rapports** : login `admin` / `admin123` → **Console Gestion** → montrer la synthèse métier horodatée (FR-023) + audit FR-020 (`GET /api/v1/admin/audit`).
14. **Démontrer la sécurité** : montrer qu'un client ne peut pas accéder à `/admin` (redirect guard + `403` backend) ni à la réservation d'un autre client (`403` IDOR).
15. **Lancer le script reproductible** : `.\scripts\demo-e2e.ps1` qui rejoue automatiquement tout le flux de bout en bout.

---

## 3. 42 Questions de Soutenance & Réponses d'Expert

### Architecture & Microservices
1. **Pourquoi avoir choisi une architecture microservices plutôt qu'un monolithe ?**
   Pour isoler les domaines à contraintes différentes (ex. forte lecture sur le catalogue `event-service`, forte contention transactionnelle sur `booking-service`, traitements asynchrones sur `notification-service`), permettre un déploiement et une scalabilité indépendants, et appliquer le principe *Database-per-Service*.
2. **Pourquoi chaque microservice a-t-il sa propre base PostgreSQL ?**
   Pour garantir le découplage fort : aucune jointure SQL croisée ni écriture directe dans la base d'un autre domaine (§7.1). Chaque service maîtrise son schéma via ses propres migrations Flyway.
3. **Quel est le rôle exact de l'API Gateway ?**
   C'est l'unique point d'entrée externe (port `8080`). Il gère le routage explicite (sans exposition automatique d'Eureka), la validation JWT en bordure, le CORS, la propagation de `X-Correlation-Id` et le Rate Limiting (`429 Too Many Requests`).
4. **Pourquoi `notification-service` et `mcp-tool-server` ne sont-ils pas exposés par le Gateway ?**
   Par principe de moindre privilège (§6.1) : `notification-service` consomme uniquement Kafka en interne, et `mcp-tool-server` est strictement réservé à `ai-assistant-service` sur le réseau privé Docker.
5. **À quoi servent Eureka et Spring Cloud Config Server ?**
   Eureka assure la découverte dynamique des instances (`lb://event-service`) sans adresses IP codées en dur ; Config Server centralise les paramètres non sensibles (délais, URLs, profils) depuis un dépôt Git dédié.
6. **Comment gérez-vous la cohérence des données sans transactions distribuées (2PC) ?**
   Par cohérence éventuelle via le **Transactional Outbox Pattern** : l'entité métier et l'événement outbox sont enregistrés dans la même transaction locale ACID, puis relayés de façon fiable vers Kafka.
7. **Pourquoi utiliser OpenFeign en plus de Kafka ?**
   Kafka gère l'asynchrone (paiement, émission de billet, notifications), mais certaines vérifications exigent une réponse synchrone immédiate (ex. vérifier qu'un événement est bien `PUBLISHED` et non commencé avant de réserver).
8. **Que se passe-t-il si `event-service` tombe en panne pendant une réservation ?**
   OpenFeign est protégé par **Resilience4j** (timeouts + Circuit Breaker). `booking-service` ne bloque pas ses connexions JDBC (l'appel Feign est exécuté *avant* la transaction DB) et renvoie une erreur contrôlée `503` sans corrompre l'inventaire.

### Concurrence, Inventaire & Transactions
9. **Comment empêchez-vous la survente (overselling) lorsque 2 clients réservent la dernière place en même temps ?**
   Au lieu d'un `SELECT` suivi d'un `UPDATE` (sujet aux race conditions), `SeatInventoryRepo.reserve` exécute un **UPDATE SQL atomique conditionnel** : `UPDATE seat_inventory SET held = held + :qty WHERE event_id = :id AND held + :qty <= :capacity`. PostgreSQL verrouille la ligne atomiquement : un seul thread obtient `1` ligne modifiée, le second obtient `0` et reçoit une erreur métier.
10. **Comment garantissez-vous qu'un double clic ou un retry réseau ne réserve pas deux fois ?**
    Via l'en-tête **`Idempotency-Key`** (contrainte `UNIQUE` en base sur `bookings.idempotency_key`). Si la même clé revient avec les mêmes paramètres, la réservation existante est renvoyée sans décrémenter à nouveau le stock.
11. **Que devient le stock si un client crée une réservation mais ne paie jamais ?**
    Chaque réservation `PENDING` a une date `expiresAt` (15 min par défaut). Un scheduler (`expireOverdueBookings`) passe les réservations échues en `EXPIRED`, restitue atomiquement les places dans `SeatInventory` et émet `BookingExpired`.
12. **Pourquoi stocker `eventTitle` et `unitPrice` directement dans la table `bookings` ?**
    C'est un **snapshot tarifaire** (§3.3, §7.1) : si l'organisateur modifie le titre ou le prix de l'événement plus tard, les commandes déjà passées conservent exactement le prix figé au moment de la réservation.
13. **Comment le stock est-il protégé contre les valeurs négatives ?**
    `SeatInventoryRepo.release` inclut la condition `WHERE held >= :quantity`, empêchant mathématiquement tout compteur négatif (FR-008).

### Paiement, Billets & Notifications
14. **Pourquoi la simulation de paiement est-elle derrière une interface `PaymentGateway` ?**
    Pour respecter le principe d'inversion de dépendance (§2.2, FR-009) : `SimulatedPaymentGateway` sert aux démos sans secrets, et un adaptateur Stripe/PayPal peut être branché sans modifier `PaymentService`.
15. **Comment empêchez-vous qu'un utilisateur appelle `/simulate` en production réelle ?**
    La propriété `ticketflow.payment.simulation-enabled` contrôle l'accès : lorsqu'elle vaut `false`, l'endpoint renvoie systématiquement `403 Forbidden` (vérifié par `SimulationDisabledTest`).
16. **Que se passe-t-il si Kafka livre deux fois le même message `PaymentSucceeded` ou `BookingConfirmed` ?**
    Chaque consommateur enregistre l'`eventId` dans une table `processed_events` dans la même transaction, et les transitions d'état (`confirm`, `markSucceeded`) sont idempotentes : aucun billet ni confirmation en double n'est jamais créé.
17. **Comment est généré le code de contrôle d'un billet et contient-il des données personnelles ?**
    Il est généré de manière aléatoire non prédictible (entropie cryptographique), sans aucune donnée personnelle (ni nom, ni e-mail, ni ID client — FR-011).
18. **Comment fonctionne le contrôle d'accès à l'entrée (scan d'un billet) ?**
    `GET /api/v1/tickets/verify/{code}` est public (ne renvoie que le statut sans PII). `POST /api/v1/tickets/verify/{code}/use` est réservé à `ORGANIZER`/`ADMIN` : il passe le billet de `ISSUED` à `USED`, et un second scan renvoie `409 Conflict`.
19. **Si l'envoi d'e-mail échoue, la réservation est-elle annulée ?**
    Non (§3.8) : les notifications sont totalement découplées via Kafka. `notification-service` journalise l'échec et applique des reprises contrôlées sans jamais impacter la réservation ni le paiement.

### Sécurité, Keycloak & IDOR
20. **Pourquoi valider le JWT à la fois dans `api-gateway` ET dans chaque microservice ?**
    C'est le principe de **défense en profondeur** : même si un appel interne contournait le Gateway, chaque service vérifie la signature JWKS, l'expiration et les rôles (`CLIENT`, `ORGANIZER`, `ADMIN`).
21. **Comment avez-vous résolu le problème d'émetteur JWT (`localhost:8180` vs `keycloak:8080`) dans Docker ?**
    En configurant `KC_HOSTNAME=http://localhost:8180` sur Keycloak pour un `iss` cohérent côté navigateur et services, tout en pointant `jwk-set-uri` vers `http://keycloak:8080/.../certs` sur le réseau interne Docker.
22. **Qu'est-ce qu'une faille IDOR et comment l'avez-vous corrigée dans TicketFlow ?**
    Une faille IDOR (*Insecure Direct Object Reference*) permettrait à un utilisateur A d'accéder à `/api/v1/bookings/42` appartenant à B. Nous avons ajouté des vérifications de propriété comparant `jwt.getSubject()` au `customerSub`/`externalId`/`ownerSub` de l'entité (avec tests `BookingIdorSecurityTest` et `EventOwnershipSecurityTest`).
23. **Un organisateur peut-il modifier ou publier l'événement d'un autre organisateur ?**
    Non : `EventService.assertCanManage` vérifie que `event.getOwnerSub()` correspond au sujet JWT de l'organisateur (seul `ROLE_ADMIN` peut intervenir sur tous les événements).
24. **Faites-vous confiance aux rôles ou au `customerId` envoyés par Angular ?**
    Jamais (FR-006, §7.2). Les endpoints `/api/v1/me/*` extraient l'identité exclusivement du claim `sub` du JWT signé par Keycloak ; les guards Angular ne sont qu'un confort UX.
25. **Comment fonctionne le Rate Limiting sur le Gateway ?**
    `RateLimitingGlobalFilter` applique une fenêtre fixe par IP client (`X-Forwarded-For`), renvoie `X-RateLimit-Limit` / `X-RateLimit-Remaining`, bloque au-delà avec `429 Too Many Requests` + `Retry-After`, tout en exemptant `/actuator/**`.
26. **Les erreurs API exposent-elles des stack traces ou des secrets ?**
    Non (`server.error.include-stacktrace=never`, gestionnaires `@RestControllerAdvice` dédiés renvoyant des erreurs métier structurées).

### Kafka & Spring Boot 4
27. **Quel bug Spring Boot 4 avez-vous découvert en testant Kafka dans Docker ?**
    Sous Spring Boot 4, la dépendance `org.springframework.kafka:spring-kafka` seule ne déclenche plus l'auto-configuration : il faut `org.springframework.boot:spring-boot-starter-kafka`. Le test E2E Docker en direct a permis de le détecter et de le corriger immédiatement.
28. **Pourquoi utiliser un format d'enveloppe normalisé (`DomainEventEnvelope`) sur Kafka ?**
    Chaque message transporte `eventId`, `eventType`, `schemaVersion`, `occurredAt`, `aggregateId`, `correlationId` et `payload` (§7.3), facilitant la traçabilité, la déduplication et l'évolution de schéma.
29. **Comment assurez-vous le suivi d'une requête à travers plusieurs microservices ?**
    `CorrelationIdGlobalFilter` génère ou propage l'en-tête `X-Correlation-Id`, qui est relayé dans les contrôleurs, dans les journaux d'audit FR-020 et dans les enveloppes Kafka.

### Assistant IA, MCP & Telegram
30. **Quel est le rôle du `mcp-tool-server` ?**
    Il sert de pare-feu applicatif entre l'IA et les microservices métier (§6.2, §7.4). Il expose uniquement 4 outils en lecture seule (`search_public_events`, `get_public_event`, `get_my_bookings`, `get_booking_status`), protégés par `X-MCP-Service-Token`.
31. **Pourquoi le LLM n'a-t-il pas accès directement à PostgreSQL ou à Eureka ?**
    Pour empêcher toute injection de prompt (*prompt injection*) d'exfiltrer des données privées ou d'exécuter des requêtes arbitraires. Toute donnée passe par les API métier autorisées.
32. **Que se passe-t-il si un utilisateur demande à l'assistant « Réserve-moi 2 billets et paie » ?**
    Conformément à **FR-018**, `AssistantOrchestrator` détecte l'intention transactionnelle et refuse explicitement d'exécuter la mutation en langage naturel, redirigeant l'utilisateur vers le parcours Web contrôlé.
33. **Comment sécurisez-vous la liaison d'un compte Telegram (FR-017) ?**
    La liaison doit impérativement démarrer depuis une session TicketFlow authentifiée : `customer-service` génère un code aléatoire `TF-XXXX-XXXX` à durée de vie courte (10 min), à **usage unique** (rejeu → `409 Conflict`) et révocable à tout moment.
34. **Comment sécurisez-vous le webhook `/webhooks/telegram` (FR-019) ?**
    Par validation de l'en-tête `X-Telegram-Bot-Api-Secret-Token` (`401` si invalide), déduplication des `update_id` déjà traités, limitation de taille des messages et repli contrôlé pour les contenus non textuels.
35. **Comment la vie privée des conversations IA est-elle respectée (FR-024) ?**
    Le contexte conversationnel est conservé uniquement en mémoire volatile avec un TTL de 30 minutes (jamais persisté en base) et peut être effacé à tout moment via `/reset` ou `DELETE /api/v1/assistant/context/{sessionId}`.

### Frontend Angular, DevOps & Qualité
36. **Pourquoi Angular 19 en mode standalone + Signals ?**
    Pour éliminer le boilerplate des `NgModule`, bénéficier d'une réactivité fine (`signal()`), d'un bundle léger (~97 Ko gzippé) et d'une architecture claire avec intercepteur JWT et guards fonctionnels.
37. **Comment sont exécutés les tests automatisés ?**
    Via `./mvnw -B -ntp verify` (tests unitaires + `@SpringBootTest` + MockMvc + concurrence + IDOR + OpenAPI + MCP + Telegram sur H2), `npm run build` pour Angular, et `scripts/demo-e2e.ps1` contre la stack Docker réelle.
38. **Que vérifie votre pipeline CI/CD GitHub Actions ?**
    `ci.yml` compile et teste les 12 modules Maven, construit les 11 images Docker, valide `docker compose config` et publie le check agrégé `ci-success` requis pour protéger `main`. `cd.yml` publie les images versionnées sur GHCR.
39. **Pourquoi utiliser des Dockerfiles multi-étapes avec un utilisateur non-root (`appuser`) ?**
    Pour réduire la taille des images finales (JRE seul sans Maven ni code source) et limiter la surface d'attaque en conteneur.
40. **Comment garantissez-vous qu'aucun secret n'est présent dans Git ?**
    Les secrets locaux sont dans `infra/.env` (ignoré par `.gitignore`), `.env.example` ne contient que des valeurs fictives de démo, et le mode démo fonctionne sans aucune clé commerciale.
41. **Quelles sont les principales limites actuelles de votre projet ?**
    Paiement et LLM configurés en mode adaptateur simulé par défaut, pas encore de stack Prometheus/Grafana/OpenTelemetry déployée, et l'échange OAuth2 Token Exchange complet entre Telegram et Keycloak reste une évolution prévue.
42. **Quelles améliorations prioriseriez-vous pour une mise en production réelle ?**
    Brancher un prestataire de paiement réel (Stripe avec vérification de signature webhook), connecter un LLM cloud via `LlmProvider`, ajouter Redis pour un rate limiting distribué multi-instances, et déployer OpenTelemetry + Grafana pour le tracing distribué.
