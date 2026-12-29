# TicketFlow — Architecture Technique & Diagrammes UML

## 1. Architecture Globale Microservices

```mermaid
flowchart LR
    Web["Angular 19 Web (:4200)"] -->|HTTPS/JSON + JWT| GW["API Gateway (:8080)"]
    TG["Telegram Bot API"] -->|Webhook + Secret| GW

    GW --> CS["Customer Service (:8081)"]
    GW --> ES["Event Service (:8082)"]
    GW --> BS["Booking Service (:8083)"]
    GW --> PS["Payment Service (:8084)"]
    GW --> TS["Ticket Service (:8085)"]
    GW --> AI["AI Assistant Service (:8088)"]

    BS -->|OpenFeign + Resilience4j| ES
    AI -->|MCP JSON-RPC 2.0 + Service Token| MCP["MCP Tool Server (:8087)"]
    MCP -->|Read-Only REST| ES
    MCP -->|Read-Only REST| BS
    AI -->|Pluggable Adapter| LLM["LLM Provider (Mock / Cloud)"]

    ES & BS & PS & TS -->|Outbox / Events| KAFKA[("Apache Kafka (:9092)")]
    KAFKA --> BS & PS & TS & NS["Notification Service (:8086)"]
    NS -->|OpenFeign| CS

    GW & CS & ES & BS & PS & TS -.->|JWKS / OIDC| KC["Keycloak 26 (:8180)"]
    CS & ES & BS & PS & TS & NS & GW -.->|Discovery| EUR["Eureka (:8761)"]
    CS & ES & BS & PS & TS & NS & GW -.->|Config| CFG["Config Server (:8888)"]
```

---

## 2. Diagramme de Cas d'Utilisation (Acteurs & Droits)

```mermaid
flowchart TD
    V["Visiteur"] --> UC1["Parcourir & filtrer le catalogue public"]
    V --> UC2["Consulter une fiche événement & tarifs"]
    V --> UC3["Vérifier un code de billet"]
    V --> UC4["Interroger l'Assistant IA (public)"]

    C["Client authentifié (CLIENT)"] --> UC5["Gérer profil, préférences & liaison Telegram"]
    C --> UC6["Réserver des places (Idempotency-Key)"]
    C --> UC7["Simuler le paiement & annuler"]
    C --> UC8["Consulter Mes réservations & Mes billets"]

    O["Organisateur (ORGANIZER)"] --> UC9["Créer / modifier / publier / fermer ses événements"]
    O --> UC10["Gérer les catégories TicketTier"]
    O --> UC11["Scanner les billets à l'entrée"]
    O --> UC12["Consulter les rapports par événement"]

    A["Administrateur (ADMIN)"] --> UC13["Consulter les journaux d'audit FR-020"]
    A --> UC14["Consulter la synthèse plateforme FR-023"]
    A --> UC15["Gérer remboursements & comptes"]
```

---

## 3. Architecture Données (Database-per-Service — PostgreSQL 16)

Chaque microservice possède sa propre base et ses propres migrations Flyway (zéro jointure inter-bases, §7.1) :

```mermaid
erDiagram
    CUSTOMER_DB_customers ||--o{ CUSTOMER_DB_telegram_links : "links"
    EVENT_DB_events ||--o{ EVENT_DB_ticket_tiers : "tiers"
    EVENT_DB_events ||--o{ EVENT_DB_audit_logs : "audited"
    BOOKING_DB_seat_inventory ||--o{ BOOKING_DB_bookings : "reserves"
    BOOKING_DB_bookings ||--o{ BOOKING_DB_outbox_events : "publishes"
    PAYMENT_DB_payment_attempts ||--o{ PAYMENT_DB_outbox_events : "publishes"
    TICKET_DB_tickets ||--o{ TICKET_DB_outbox_events : "publishes"
```

---

## 4. Diagramme de Séquence — Réservation, Paiement Kafka & Émission de Billet

```mermaid
sequenceDiagram
    actor Client
    participant Web as Angular Web
    participant GW as API Gateway
    participant BS as Booking Service
    participant ES as Event Service
    participant K as Apache Kafka
    participant PS as Payment Service
    participant TS as Ticket Service
    participant NS as Notification Service

    Client->>Web: Choisit événement + quantité
    Web->>GW: POST /api/v1/bookings (JWT + Idempotency-Key)
    GW->>BS: Vérifie JWT + relaie X-Correlation-Id
    BS->>ES: OpenFeign GET /api/v1/events/{id} (Resilience4j)
    ES-->>BS: Event PUBLISHED + prix + capacité
    BS->>BS: UPDATE atomique SeatInventory + INSERT Booking + Outbox
    BS-->>Web: 201 Created (PENDING)

    BS->>K: BookingCreated (Outbox relay)
    K->>PS: Consomme BookingCreated (idempotent)
    PS->>PS: Crée PaymentAttempt (PENDING)

    Client->>Web: Clique "Payer (Démo SUCCESS)"
    Web->>GW: POST /api/v1/payments/{id}/simulate
    GW->>PS: Simule SUCCESS + Outbox
    PS->>K: PaymentSucceeded

    K->>BS: Consomme PaymentSucceeded -> CONFIRMED + Outbox
    BS->>K: BookingConfirmed
    K->>TS: Consomme BookingConfirmed -> Émet billet unique (code opaque)
    TS->>K: TicketIssued
    K->>NS: Consomme TicketIssued -> Envoie notification idempotente
```

---

## 5. Diagramme de Séquence — Assistant IA / Telegram & Garde-fou MCP (FR-018)

```mermaid
sequenceDiagram
    actor User as Utilisateur Telegram / Web
    participant GW as API Gateway
    participant AI as AI Assistant Service
    participant MCP as MCP Tool Server
    participant ES as Event Service

    User->>GW: "Quels événements à Casablanca ?"
    GW->>AI: POST /webhooks/telegram (Secret validé + déduplication)
    AI->>AI: Vérifie garde-fou FR-018 (aucune mutation autorisée)
    AI->>MCP: POST /mcp tools/call search_public_events (X-MCP-Service-Token)
    MCP->>MCP: Vérifie allowlist (4 outils lecture seule)
    MCP->>ES: GET /api/v1/events?venue=Casablanca
    ES-->>MCP: Liste événements PUBLISHED
    MCP-->>AI: Résultat structuré minimal
    AI-->>User: Réponse synthétisée par LlmProvider
```

---

## 6. Installation et Déploiement Reproductible (Docker Compose)

```powershell
# 1. Préparer les variables locales (aucun secret réel)
Copy-Item .env.example infra\.env

# 2. Construire et démarrer les 15 conteneurs
docker compose -f infra/docker-compose.yml up -d --build

# 3. Vérifier l'état de santé
docker compose -f infra/docker-compose.yml ps

# 4. Exécuter le scénario de démonstration bout-en-bout
.\scripts\demo-e2e.ps1
```
