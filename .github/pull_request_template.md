## Résumé

<!-- Décrire le changement et le problème résolu. Lier le ticket ou l'issue si besoin. -->

## Type de changement

- [ ] Fonctionnalité
- [ ] Correction
- [ ] CI/CD ou infrastructure
- [ ] Documentation
- [ ] Maintenance

## Vérifications

- [ ] `./mvnw -B -ntp verify` passe localement (ou non applicable)
- [ ] `docker compose --env-file .env.example -f infra/docker-compose.yml config --quiet` passe
- [ ] Les images Docker concernées se construisent
- [ ] Aucun secret, jeton ou fichier `.env` n'est ajouté
- [ ] La documentation est mise à jour si nécessaire

## Tests effectués

<!-- Commandes, scénarios, captures éventuelles. -->
