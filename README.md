# TicketFlow

[![CI](https://github.com/SoufianeQerqach/TicketFlow_Project/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/SoufianeQerqach/TicketFlow_Project/actions/workflows/ci.yml)
[![CD](https://github.com/SoufianeQerqach/TicketFlow_Project/actions/workflows/cd.yml/badge.svg?branch=main)](https://github.com/SoufianeQerqach/TicketFlow_Project/actions/workflows/cd.yml)

Plateforme de billetterie basée sur des microservices **Spring Boot 4 / Spring Cloud 2025.1** :
catalogue d'événements, comptes clients, réservations, paiement simulé, émission de billets,
notifications et communication événementielle avec Kafka.

## État actuel

| Module | Port | Responsabilité | État |
|---|---:|---|---|
| `api-gateway` | 8080 | Point d'entrée HTTP, routes `/api/v1/...`, CORS, corrélation | Implémenté |
| `discovery-server` | 8761 | Annuaire Eureka | Implémenté |
| `config-server` | 8888 | Configuration centralisée depuis [ticket-config](https://github.com/SoufianeQerqach/ticket-config) | Implémenté |
| `customer-service` | 8081 | Comptes et profils clients | Implémenté |
| `event-service` | 8082 | Catalogue, publication et fermeture des événements | Implémenté |
| `booking-service` | 8083 | Réservations, inventaire atomique, expirations, outbox | Implémenté |
| `payment-service` | 8084 | Paiement simulé et événements de paiement | Implémenté |
| `ticket-service` | 8085 | Émission et consultation des billets | Implémenté |
| `notification-service` | 8086 | Notifications idempotentes avec reprises | Implémenté, non exposé par le gateway |
| `mcp-tool-server` | 8087 | Serveur d'outils MCP (4 outils lecture seule allowlistés) | Implémenté, réseau privé |
| `ai-assistant-service` | 8088 | Assistant IA (LLM interchangeable, client MCP, webhook Telegram) | Implémenté |
| `frontend` (Angular 19) | 4200 | Catalogue public, espace client, console organisateur/admin | Implémenté |

Les services utilisent H2 en mémoire par défaut. Le profil `postgres`, activé par Docker Compose,
utilise PostgreSQL et des migrations Flyway. Kafka assure la communication asynchrone,
OpenFeign et Resilience4j les appels synchrones protégés, Keycloak/OIDC l'authentification JWT
et les rôles (`CLIENT`, `ORGANIZER`, `ADMIN`), `springdoc-openapi` la documentation OpenAPI v3
(`/v3/api-docs`, `/swagger-ui.html`), et Eureka la découverte de services.

Des scripts de démonstration bout-en-bout reproductibles sont disponibles dans `scripts/demo-e2e.sh`
et `scripts/demo-e2e.ps1`.

## Démarrage rapide avec Docker Compose

Prérequis : Docker Engine ou Docker Desktop avec le plugin Compose v2. Prévoir au moins 8 Gio de RAM
pour les 9 services Java, Kafka et PostgreSQL.

```bash
cp .env.example infra/.env
docker compose -f infra/docker-compose.yml up -d --build
docker compose -f infra/docker-compose.yml ps
```

Sous Windows PowerShell :

```powershell
Copy-Item .env.example infra/.env
docker compose -f infra/docker-compose.yml up -d --build
docker compose -f infra/docker-compose.yml ps
```

Le fichier `infra/.env` contient les valeurs locales de démonstration et n'est pas versionné.
Compose charge automatiquement le `.env` situé dans le dossier du fichier Compose (`infra/`).
Pour utiliser un autre fichier : `docker compose --env-file .env -f infra/docker-compose.yml ...`.

Points d'accès utiles :

- API Gateway : http://localhost:8080 — santé : http://localhost:8080/actuator/health
- Eureka : http://localhost:8761
- Config Server : http://localhost:8888
- PostgreSQL : `localhost:5432` ; Kafka (listener externe) : `localhost:9092`

Arrêt et nettoyage :

```bash
docker compose -f infra/docker-compose.yml down
# Attention : l'option -v supprime aussi les volumes PostgreSQL et Kafka.
```

## Tests et vérifications locales

```bash
./mvnw -B -ntp verify
docker compose --env-file .env.example -f infra/docker-compose.yml config --quiet
```

Pour construire une image isolée (le contexte est toujours la racine du dépôt) :

```bash
docker build -f services/event-service/Dockerfile -t ticketflow/event-service:local .
```

## Intégration et livraison continues

- **[CI](.github/workflows/ci.yml)** : déclenchée sur les pull requests, les pushes vers `main`/`develop` et manuellement.
  Elle compile et teste tous les modules Maven, construit les 9 images Docker, valide Docker Compose,
  puis publie le résumé `ci-success`. Ce résumé est le contrôle requis par la protection de `main`.
- **[CD](.github/workflows/cd.yml)** : déclenchée sur les pushes vers `main`, les tags `vX.Y.Z` et manuellement.
  Elle publie chaque image sur GitHub Container Registry :
  `ghcr.io/soufianeqerqach/ticketflow/<service>:sha-<commit>`, `:main` et, pour un tag de version, `:<version>`.

Le pipeline produit des images versionnées prêtes à être déployées. **Le déploiement sur un serveur
n'est pas automatisé**, faute d'hébergeur cible retenu pour le moment. Voir
[docs/devops/ci-cd.md](docs/devops/ci-cd.md) pour le détail des jobs, des permissions et des images.

## Workflow Git

- `main` est la branche stable et protégée : toute modification arrive par pull request avec `ci-success` vert.
- `develop` reçoit les évolutions validées.
- Une contribution part d'une branche `feat/...`, `fix/...`, `ci/...`, `docs/...` ou `chore/...`, puis fait l'objet
  d'une pull request vers `develop`. La synchronisation `develop` → `main` se fait aussi par pull request.

Les conventions de commits, de branches et de revue sont décrites dans [CONTRIBUTING.md](CONTRIBUTING.md).
Les modèles de pull request et d'issues sont dans `.github/`.

## Structure du dépôt

```text
.github/             workflows CI/CD, Dependabot, modèles de PR et d'issues
docs/devops/         documentation d'exploitation CI/CD
infra/               Docker Compose et scripts d'initialisation PostgreSQL
services/            un microservice Spring Boot par dossier (Dockerfile inclus)
pom.xml              parent Maven et déclaration des 9 modules
```

## Documentation

- [Contribuer](CONTRIBUTING.md)
- [Intégration et livraison continues](docs/devops/ci-cd.md)
- [Workflow CI](.github/workflows/ci.yml) et [workflow CD](.github/workflows/cd.yml)
- [Dépôt de configuration](https://github.com/SoufianeQerqach/ticket-config)
