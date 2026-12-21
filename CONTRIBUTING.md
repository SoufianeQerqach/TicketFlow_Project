# Contribuer à TicketFlow

Merci de garder `main` stable et vérifiable. Les évolutions passent par des pull requests
avec une CI verte.

## Branches

- `main` : version stable, protégée.
- `develop` : intégration des évolutions validées.
- Branches de travail créées depuis `develop` :
  - `feat/<sujet>` pour une fonctionnalité ;
  - `fix/<sujet>` pour une correction ;
  - `ci/<sujet>` pour le pipeline ;
  - `docs/<sujet>` pour la documentation ;
  - `chore/<sujet>` pour la maintenance.

## Commits

Utiliser des messages courts et explicites, de préférence au format
[Conventional Commits](https://www.conventionalcommits.org/) :

```text
feat(booking): empêcher la survente sur le dernier siège
fix(gateway): rétablir la route des réservations
ci: construire les images Docker dans la CI
docs: documenter la publication sur GHCR
```

Un commit doit raconter une intention et ne jamais contenir de secret, de fichier `.env`
ou de fichier généré (`target/`, archives, journaux, etc.).

## Cycle d'une pull request

1. Mettre `develop` à jour, puis créer la branche de travail.
2. Implémenter le changement et lancer localement :

   ```bash
   ./mvnw -B -ntp verify
   docker compose --env-file .env.example -f infra/docker-compose.yml config --quiet
   ```

3. Pousser la branche et ouvrir une pull request vers `develop`.
4. La CI GitHub Actions doit être verte. Le job agrégé **`ci-success`** résume :
   - `backend` : compilation et tests Maven ;
   - `docker_build` : construction des 9 images Docker ;
   - `compose_config` : validation de `infra/docker-compose.yml`.
5. Fusionner après revue. La synchronisation vers `main` se fait par une pull request
   `develop` → `main`. La protection de `main` exige `ci-success` et interdit les force-push.

Le modèle de pull request rappelle la checklist. Pour une modification visuelle ou
fonctionnelle, joindre une capture ou un scénario de reproduction.

## Tests et secrets

- Ne jamais committer un mot de passe, un jeton, une clé privée ou un fichier `.env`.
  Copier `.env.example` vers `infra/.env` pour le développement local.
- Les secrets de CI/CD sont fournis par GitHub (`GITHUB_TOKEN`) ou par les secrets du dépôt.
  Le workflow CD ne reçoit que les permissions strictement nécessaires à la publication.
- Les bases H2 servent aux tests ; PostgreSQL est utilisé par le profil `postgres` de Compose.

## Releases

Après fusion dans `main`, créer éventuellement un tag de version sémantique :

```bash
git tag v0.2.0
git push origin v0.2.0
```

Le workflow CD publie alors les images avec les tags `sha-<commit>`, `main` et la version
semver correspondante.
