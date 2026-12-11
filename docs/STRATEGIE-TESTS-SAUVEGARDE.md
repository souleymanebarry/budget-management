# Stratégie de tests et de sauvegarde — budget-management

2026-12-11 · ticket #21

## Pourquoi

- L'API ne fournit que **90 jours** d'historique, et l'export de l'espace client est limité de la même façon (#20).
  Au-delà, **la base est la seule copie** des transactions : la perdre est irréversible.
- Les tests doivent garantir la synchro sans doublon et la catégorisation, dont dépend la confiance dans toutes les alertes.

## Tests

| Niveau | Convention | Outils | Lancement |
| --- | --- | --- | --- |
| Unitaire | `*Test` | JUnit 5, AssertJ, Mockito | `./mvnw test` (surefire) |
| Tranche web | `*Test` (`@WebMvcTest`) | MockMvc | `./mvnw test` |
| Tranche JPA | `*IntegrationTest` (`@DataJpaTest`) | Testcontainers PostgreSQL | `./mvnw test` |
| Intégration bout en bout | `*IT` (`@SpringBootTest`) | Testcontainers PostgreSQL, WireMock, jeu SQL `scripts/data-it.sql` | `./mvnw verify` (failsafe) |
| Architecture | `*Test` | ArchUnit (adaptateur Enable Banking isolé) | `./mvnw test` |
| Garde-fou données | `NoRealBankDataTest` | détection d'IBAN valides dans les sources | `./mvnw test` |

Règles :
- **Données inventées uniquement** : fixtures Enable Banking dans `src/test/resources/enable-banking/fixtures/`, jeu SQL des IT.
- **Temps maîtrisé** : horloge injectable (`Clock`) ; en Java, jamais de `now()` sans `Clock`.
- **Base réelle, pas H2** : PostgreSQL 18 en conteneur, migrations Liquibase appliquées comme en production.
- **CI** : `./mvnw -B -ntp verify` sur chaque PR et chaque push sur `main` (`.github/workflows/backend-ci.yml`).
  Une PR ne se fusionne pas si la CI est rouge.
- **Pas d'objectif chiffré de couverture** : chaque règle métier (dédoublonnage, catégorisation, récap, budgets)
  a au moins un test, chaque bug corrigé reçoit un test qui le reproduit.

## Sauvegarde locale (dès maintenant)

La base locale contient déjà de l'historique réel, bientôt irremplaçable.

- **Script** `pg_dump` (format custom, compressé) depuis le conteneur PostgreSQL de `compose.yaml`.
- **Destination hors du dépôt** : par défaut `~/Documents/myApp/`, fichiers lisibles par le seul utilisateur (`600`).
- **Fréquence** : quotidienne (cron) et avant toute opération risquée (migration, nettoyage).
- **Rétention** : les 30 derniers dumps.
- **Copie hors de la machine** recommandée (support chiffré), une perte du disque emportant tout le reste.
- **Restauration vérifiée** dans un PostgreSQL jetable, avec comparaison du nombre de lignes par table.

Utilisation, depuis `backend/`, avec le conteneur PostgreSQL local démarré :

```bash
scripts/backup-local-db.sh             # dump dans ~/Documents/myApp/ (BACKUP_DIR, BACKUP_KEEP)
scripts/verify-backup.sh               # restaure le dernier dump et compare les comptages
scripts/verify-backup.sh <fichier>     # vérifie un dump précis
```

Sauvegarde quotidienne par cron (`crontab -e`), si la machine est allumée à midi :

```
0 12 * * * /chemin/vers/budget-management/backend/scripts/backup-local-db.sh >> ~/Documents/myApp/backup.log 2>&1
```

Restauration réelle (après perte de la base locale) : recréer le conteneur, puis
`docker compose exec -T postgres pg_restore -U budget -d budget --no-owner --clean --if-exists < <dump>`.

## Migration local → AWS

Au moment de la mise en ligne, la base locale est la seule copie de l'historique.

1. **Arrêter la synchro locale** : la base ne bouge plus.
2. **`pg_dump` de la base locale**, conservé hors du dépôt.
3. **Restauration sur l'EC2**, puis comparaison du nombre de lignes par table entre les deux bases.
4. **Conserver le dump local** jusqu'à la première restauration réussie d'une sauvegarde S3.

## Sauvegarde en production (#29)

| Élément | Choix |
| --- | --- |
| Export | `pg_dump` quotidien vers S3, chiffré (SSE-KMS), bucket privé avec versionnage |
| Rétention | 30 jours pour les quotidiennes, 12 mois pour une sauvegarde mensuelle (règles de cycle de vie S3) |
| Instantanés | instantanés EBS quotidiens conservés 7 jours (Data Lifecycle Manager) |
| Test de restauration | mensuel, dans un PostgreSQL jetable, avec contrôle du nombre de lignes par table |
| Surveillance | alerte CloudWatch si aucune sauvegarde réussie depuis 26 h |

Une sauvegarde jamais restaurée n'est pas une sauvegarde : le test de restauration est le vrai livrable de #29.
