# TicketFlow — Rapport d'Audit Complet & Matrice de Traçabilité (FR-001 à FR-024)

## 1. Inventaire complet du dépôt

| Composant | Technologie | Port | Base de données | Rôle |
|---|---|---:|---|---|
| `frontend` | Angular 19 (standalone, Nginx) | 4200 | — | Interface visiteur, espace client, console organisateur/admin, Assistant IA |
| `api-gateway` | Spring Cloud Gateway WebFlux | 8080 | — | Point d'entrée unique, validation JWT, CORS, `X-Correlation-Id`, Rate Limiting |
| `discovery-server` | Spring Cloud Netflix Eureka | 8761 | — | Registre et découverte des microservices |
| `config-server` | Spring Cloud Config | 8888 | Git (`ticket-config`) | Configuration centralisée non secrète |
| `customer-service` | Spring Boot 4, JPA, Flyway | 8081 | `customer_db` (PG) | Comptes clients, profils, préférences, liaison Telegram FR-017 |
| `event-service` | Spring Boot 4, JPA, Flyway, Kafka | 8082 | `event_db` (PG) | Catalogue public, cycle de vie `DRAFT→PUBLISHED→CLOSED→ARCHIVED`, `TicketTier`, Audit FR-020 |
| `booking-service` | Spring Boot 4, OpenFeign, Resilience4j, Kafka | 8083 | `booking_db` (PG) | Réservations, inventaire atomique (`SeatInventory`), expiration TTL, Outbox, Audit, Rapports FR-023 |
| `payment-service` | Spring Boot 4, JPA, Flyway, Kafka | 8084 | `payment_db` (PG) | Tentatives de paiement, simulation démo, remboursements, Outbox, Audit |
| `ticket-service` | Spring Boot 4, JPA, Flyway, Kafka | 8085 | `ticket_db` (PG) | Émission de billets uniques opaques, vérification publique, scan d'entrée |
| `notification-service` | Spring Boot 4, OpenFeign, Kafka | 8086 | `notification_db` (PG) | Consommation Kafka, notifications idempotentes avec reprises (interne, non routé) |
| `mcp-tool-server` | Spring Boot 4 (MCP Streamable HTTP) | 8087 | — | 4 outils lecture seule allowlistés (§7.4), réseau privé, `X-MCP-Service-Token` |
| `ai-assistant-service` | Spring Boot 4 | 8088 | Mémoire TTL | Orchestration LLM interchangeable (`MockLlmProvider`), client MCP, garde-fous FR-018, webhook Telegram |
| `ticketflow-keycloak` | Keycloak 26 | 8180 | Interne | Fournisseur d'identité OIDC/JWT (realm `ticketflow`, rôles `CLIENT`, `ORGANIZER`, `ADMIN`) |
| `ticketflow-kafka` | Apache Kafka 3.8 (KRaft) | 9092 | Volume | Bus événementiel asynchrone |
| `ticketflow-postgres` | PostgreSQL 16 | 5432 | `postgres_data` | 6 bases isolées (`customer_db`, `event_db`, `booking_db`, `payment_db`, `ticket_db`, `notification_db`) |

---

## 2. Matrice de traçabilité des exigences (FR-001 à FR-024)

| ID | Exigence | Implémentation & Fichiers clés | Statut | Validation |
|---|---|---|---|---|
| **FR-001** | Catalogue public paginé | `EventController.listPublic`, `CatalogComponent` | IMPLEMENTED AND VERIFIED | `EventControllerTest`, E2E Docker |
| **FR-002** | Recherche et filtres validés | `EventSpecifications`, `EventSearchFilter`, `CatalogComponent` | IMPLEMENTED AND VERIFIED | `EventControllerTest`, `ng build` |
| **FR-003** | Fiche événement (zéro fuite brouillon) | `EventService.getPublic` (404 si non `PUBLISHED`), `TicketTierController`, `EventDetailComponent` | IMPLEMENTED AND VERIFIED | `EventControllerTest`, `TicketTierTest` |
| **FR-004** | Gestion événementielle + propriété | `EventController`, `EventAdminController`, `EventService.assertCanManage`, `AdminConsoleComponent` | IMPLEMENTED AND VERIFIED | `EventControllerTest`, `EventOwnershipSecurityTest` |
| **FR-005** | Comptes, profil, fermeture | `MeCustomerController`, `CustomerController`, `CustomerService` | IMPLEMENTED AND VERIFIED | `CustomerControllerTest`, `CustomerServiceTest` |
| **FR-006** | Rôles & permissions côté serveur | Keycloak 26 + `SecurityConfig` (Gateway + 5 services) + contrôle IDOR + Guards Angular | IMPLEMENTED AND VERIFIED | `GatewayRoutingTest`, `BookingIdorSecurityTest`, `EventOwnershipSecurityTest` |
| **FR-007** | Réservation (idempotence, snapshot prix) | `BookingController`, `BookingService.book` (`Idempotency-Key`) | IMPLEMENTED AND VERIFIED | `BookingApiTest`, E2E Docker |
| **FR-008** | Inventaire atomique & expiration TTL | `SeatInventoryRepo.reserve/release` (UPDATE atomique), `BookingService.expireOverdueBookings` | IMPLEMENTED AND VERIFIED | `BookingApiTest` (test de concurrence multi-thread) |
| **FR-009** | Paiement simulé & adaptateur | `PaymentGateway`, `SimulatedPaymentGateway`, `PaymentController` (désactivable en prod) | IMPLEMENTED AND VERIFIED | `PaymentFlowTest`, `SimulationDisabledTest`, E2E Docker |
| **FR-010** | Confirmation unique post-paiement | `PaymentEventHandler`, `Booking.confirm` (idempotent) | IMPLEMENTED AND VERIFIED | `PaymentEventHandlerTest`, E2E Docker |
| **FR-011** | Billets uniques opaques & contrôle | `TicketService`, `TicketController.verify/use` (code aléatoire sans PII) | IMPLEMENTED AND VERIFIED | `TicketFlowTest`, E2E Docker |
| **FR-012** | Annulation & remboursement | `BookingService.cancel`, `PaymentService.refund`, `onBookingCancelled` | IMPLEMENTED AND VERIFIED | `BookingApiTest`, `PaymentFlowTest` |
| **FR-013** | Espace client strictement isolé | `/api/v1/me/bookings`, `/api/v1/me/tickets`, `/api/v1/me/profile` (sujet JWT uniquement) | IMPLEMENTED AND VERIFIED | `BookingIdorSecurityTest`, `TicketFlowTest` |
| **FR-014** | Notifications Kafka idempotentes | `NotificationEventListener`, `NotificationService`, préférences client | IMPLEMENTED AND VERIFIED | `NotificationFlowTest` |
| **FR-015** | Assistant événementiel public | `AssistantOrchestrator`, `McpClient`, `McpToolRegistry`, `AssistantComponent` | IMPLEMENTED AND VERIFIED | `AiAssistantTest`, `McpToolServerTest` |
| **FR-016** | Assistant personnel (scope lié) | `get_my_bookings` / `get_booking_status` exigeant jeton lié vérifié | PARTIALLY IMPLEMENTED | `AiAssistantTest`, `McpToolServerTest` *(échange jeton Telegram↔Keycloak en mode démo)* |
| **FR-017** | Liaison Telegram (code court, usage unique, révocable) | `TelegramLinkController`, `TelegramLinkService`, UI `MyTicketsComponent`, `/link` bot | IMPLEMENTED AND VERIFIED | `TelegramLinkTest`, `TelegramWebhookTest` |
| **FR-018** | Limites d'action agentique | Allowlist 4 outils lecture seule MCP + refus explicite des mutations dans `AssistantOrchestrator` | IMPLEMENTED AND VERIFIED | `McpToolServerTest`, `AiAssistantTest` |
| **FR-019** | Webhook Telegram sécurisé & dédupliqué | `TelegramWebhookController` (`X-Telegram-Bot-Api-Secret-Token`, `update_id`, repli non-texte) | IMPLEMENTED AND VERIFIED | `TelegramWebhookTest` |
| **FR-020** | Administration et journal d'audit | `AuditLog` + `AuditService` + endpoints `ADMIN` sur `event`, `booking`, `payment` | IMPLEMENTED AND VERIFIED | `BookingAuditTest`, `PaymentAuditTest`, `GatewayRoutingTest` |
| **FR-021** | Santé et support sans fuite | Actuator `health`/`info` (`show-details=never`), `include-stacktrace=never`, `X-Correlation-Id` | IMPLEMENTED AND VERIFIED | `GatewayRoutingTest`, Docker healthchecks 15/15 |
| **FR-022** | Responsive & accessibilité | CSS responsive, lien d'évitement clavier, focus visible, attributs ARIA | IMPLEMENTED AND VERIFIED | `ng build --configuration production` |
| **FR-023** | Rapports métier horodatés | `BookingReportController` (`/summary`, `/events/{id}`), KPI dans `AdminConsoleComponent` | IMPLEMENTED AND VERIFIED | `BookingReportTest`, `GatewayRoutingTest` |
| **FR-024** | Réinitialisation du contexte IA | `ConversationContextStore` (TTL 30m), `DELETE /api/v1/assistant/context/{sessionId}`, `/reset` | IMPLEMENTED AND VERIFIED | `AiAssistantTest`, `TelegramWebhookTest` |

---

## 3. Erreurs critiques identifiées et corrigées lors de l'audit

| Priorité | Problème identifié | Impact | Correction appliquée |
|---|---|---|---|
| **P0** | **IDOR sur `booking-service`, `ticket-service`, `customer-service`, `event-service`** | Un `CLIENT` pouvait lire/annuler la réservation ou le billet d'un autre client, ou un `ORGANIZER` publier l'événement d'un autre | Contrôle strict de propriété (`customerSub` / `externalId` / `ownerSub` vs `auth.getName()`, bypass `ROLE_ADMIN`) + tests `BookingIdorSecurityTest` & `EventOwnershipSecurityTest` |
| **P0** | **Auto-configuration Kafka absente sous Spring Boot 4** | Les 5 services déclaraient `spring-kafka` au lieu de `spring-boot-starter-kafka` : `KafkaTemplate` restait `null` en Docker | Migration des 5 `pom.xml` vers `org.springframework.boot:spring-boot-starter-kafka` — vérifié par E2E Docker complet |
| **P0** | **Conflit JWT `issuer-uri` Docker vs Navigateur** | Jetons émis sur `localhost:8180` rejetés (`401`) par les services Docker qui attendaient `keycloak:8080` | Ajout de `KC_HOSTNAME=http://localhost:8180` et configuration `jwk-set-uri` interne sur les 6 services |
| **P0** | **CORS Keycloak bloqué sur `ticketflow-cli`** | Le login Angular (`localhost:4200`) échouait sur le navigateur | Ajout de `webOrigins: ["http://localhost:4200"]` dans `infra/keycloak/ticketflow-realm.json` |
| **P1** | **Incohérence DTO `TicketResponse`** | Frontend & scripts lisaient `controlCode` / `VALID` alors que l'API renvoie `code` / `ISSUED` | Alignement complet du modèle Angular, de `MyTicketsComponent` et de `scripts/demo-e2e.*` |
| **P1** | **Paiement client bloqué dans Angular** | Le client ne pouvait pas récupérer l'ID de son `PaymentAttempt` (`GET /payments` est `ADMIN`) | Ajout de `GET /api/v1/payments/booking/{bookingId}` + boutons directs sur chaque réservation `PENDING` |
| **P1** | **`customerId: 1` codé en dur dans la réservation Angular** | Toutes les réservations web utilisaient l'ID 1 | Récupération dynamique du vrai `customerId` via `GET /api/v1/me/profile` + sélecteur `TicketTier` |
| **P1** | **Routes manquantes sur `api-gateway` & Guards Angular** | `/api/v1/assistant/**` non routé ; routes privées Angular sans `CanActivateFn` | Routage Gateway + page `/assistant` + `authGuard` & `organizerGuard` |
| **P2** | **CD GitHub Actions incomplet & Lombok JDK 25** | `cd.yml` oubliait `mcp-tool-server` et `ai-assistant-service` ; Lombok échouait sur JDK 25 | Alignement `cd.yml` sur 11 services + `annotationProcessorPaths` dans `event-service/pom.xml` |

---

## 4. Limites connues et perspectives honnêtes
- **LLM & E-mail en mode démo** : `MockLlmProvider` et `LogEmailChannel` sont actifs par défaut pour garantir une démonstration 100 % reproductible sans clé payante ni secret (§1, §8.1). L'architecture par interfaces (`LlmProvider`, `PaymentGateway`, `EmailChannel`) permet de brancher un fournisseur réel (Gemini/OpenAI, Stripe, SMTP) sans modifier le cœur métier.
- **Liaison Telegram → Jeton utilisateur** : la génération/vérification/révocation du code unique (FR-017) est complète ; en production, un flux d'échange OAuth2 Token Exchange (Keycloak) permettrait au bot d'obtenir un jeton scopé au nom de l'utilisateur lié.
- **Politique de remboursement** : le remboursement intégral est déclenché à l'annulation d'une commande confirmée (FR-012) ; des règles de pénalités/délais (ex. -20 % à J-2) ne sont pas figées dans le CdC et restent paramétrables ultérieurement.
