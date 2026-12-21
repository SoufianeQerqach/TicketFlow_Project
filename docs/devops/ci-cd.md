# Intégration et livraison continues

Les deux pipelines sont définis dans `.github/workflows/` et utilisent uniquement
`GITHUB_TOKEN`, sans clé cloud ni secret applicatif versionné.

## CI — `ci.yml`

Déclencheurs : `push` vers `main` ou `develop`, toute pull request, et `workflow_dispatch`.

| Job | Rôle | Durée limite |
|---|---|---:|
| `backend` | `./mvnw -B -ntp verify` sur les 9 modules, Java 21 Temurin et cache Maven | 25 min |
| `docker_build` (matrice de 9) | Construit chaque image avec `docker/build-push-action`, sans la publier | 40 min |
| `compose_config` | `docker compose --env-file .env.example -f infra/docker-compose.yml config --quiet` | 10 min |
| `ci-success` | Agrège les résultats ; échoue si un job précédent n'est pas `success` | 5 min |

Le job `ci-success` est le **contrôle requis** par la protection de `main`.
Les jobs ont des permissions en lecture seule (`contents: read`). Une nouvelle exécution
sur une pull request annule l'ancienne grâce à `concurrency`. Les rapports Surefire sont
publiés comme artefact pendant 7 jours en cas d'échec.

## CD — `cd.yml`

Déclencheurs : `push` vers `main`, tags `vX.Y.Z`, et `workflow_dispatch` sur `main` ou un tag.

Pour chacun des 9 microservices, le workflow :

1. s'authentifie auprès de GitHub Container Registry avec `GITHUB_TOKEN` ;
2. calcule les tags avec `docker/metadata-action` ;
3. construit l'image `linux/amd64` et la pousse avec ses métadonnées de provenance et son SBOM.

Les images sont nommées :

```text
ghcr.io/soufianeqerqach/ticketflow/<service>:sha-<sha-complet-du-commit>
ghcr.io/soufianeqerqach/ticketflow/<service>:main
ghcr.io/soufianeqerqach/ticketflow/<service>:<version-semver>
```

Le tag `sha-...` est le tag recommandé pour identifier précisément un build. Les tags `main`
et de version sont mobiles et doivent être préférés uniquement pour une démonstration.
Chaque image peut être récupérée avec :

```bash
docker pull ghcr.io/soufianeqerqach/ticketflow/api-gateway:main
```

Les paquets GHCR sont privés par défaut. Pour les récupérer depuis une autre machine,
se connecter avec un jeton GitHub disposant de `read:packages` :

```bash
echo "$GHCR_TOKEN" | docker login ghcr.io -u SoufianeQerqach --password-stdin
```

Le workflow CD est sérialisé pour une même référence. Il ne déploie pas encore sur un
serveur : aucun hébergeur cible n'a été retenu. Les images publiées constituent donc le
livrable de la livraison continue, prêt pour un déploiement ultérieur.

## Flux de publication

```text
branche → PR vers develop → CI verte → fusion → PR develop → main → CI + CD → GHCR
```

La protection de `main` exige une pull request, le contrôle `ci-success`, une branche à jour
et interdit les force-push et suppressions. Les administrateurs y sont soumis.

## Commandes locales équivalentes

```bash
./mvnw -B -ntp verify
docker compose --env-file .env.example -f infra/docker-compose.yml config --quiet
docker build -f services/api-gateway/Dockerfile -t ticketflow/api-gateway:local .
```

## Ajouter un microservice

1. Ajouter le module dans le `pom.xml` parent, le service dans `infra/docker-compose.yml`
   et son `Dockerfile`.
2. Ajouter son nom dans les matrices `docker_build` de `ci.yml` et `publish` de `cd.yml`.
3. Ajouter le dossier du Dockerfile dans `.github/dependabot.yml`.
4. Vérifier localement la CI, puis ouvrir une pull request.
