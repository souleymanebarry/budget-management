# budget-management

Application web personnelle de suivi des dépenses : elle récupère les transactions d'un compte courant
La Banque Postale via [Enable Banking](https://enablebanking.com), les catégorise et envoie des alertes
par email et notification push.

Usage strictement personnel : un seul utilisateur, deux appareils (Android et ordinateur).

## Fonctionnalités visées

- Synchronisation planifiée des transactions (toutes les 6 h) et bouton « actualiser ».
- Catégorisation par règles, avec correction manuelle.
- Budgets par catégorie, alerte à 80 % et récap hebdomadaire.
- PWA de consultation sur téléphone et ordinateur, connexion par passkeys.
- Plus tard : abonnements, charges fixes, dépenses inhabituelles, puis multi-comptes et multi-banques.

Hors périmètre : paiements et virements, autres utilisateurs, catégorisation par IA.

## État du projet

| Phase | Contenu | État |
| --- | --- | --- |
| 0 | Spike Enable Banking | terminé (Go) |
| 1a | Socle local : modèle de données, synchro, catégorisation, récap email | en cours |
| 1b | Interface Angular PWA, infra AWS, passkeys | à venir |
| 2 | Alertes | à venir |
| 3 | Analyses : abonnements, charges fixes, dépenses inhabituelles | à venir |
| 4 | Multi-comptes, multi-banques | à venir |

Le détail est suivi dans les [milestones et tickets GitHub](../../milestones).

## Stack

| Domaine | Choix |
| --- | --- |
| Backend | Java 25, Spring Boot 4.2, Maven |
| Persistance | PostgreSQL, Spring Data JPA, Liquibase |
| Tests | JUnit 5, Testcontainers, WireMock |
| Front | Angular (PWA), Web Push |
| Infra | AWS Stockholm (EC2, S3, CloudFront, SES…), Terraform, Docker Compose |
| CI/CD | GitHub Actions, images sur GHCR |

## Structure du dépôt

```
backend/    API Spring Boot (Maven)
docs/       cadrage, roadmap, résultats du spike, procédures
```

À venir : `frontend/` (Angular), `infra/` (Terraform), `.github/workflows/` (CI/CD).

## Démarrer en local

Prérequis : JDK 25, Docker (pour Testcontainers).

```bash
cd backend
./mvnw clean verify       # build + tests
./mvnw spring-boot:run    # lancer l'application
```

Secrets locaux, dans `backend/` (fichiers ignorés par git) : copier `enable-banking.properties.example` en
`enable-banking.properties`, ou `.env.example` en `.env`, puis renseigner l'id de l'application Enable Banking
et le chemin de la clé privée (stockée hors du dépôt). Les variables d'environnement `ENABLE_BANKING_*` ont
priorité. Sans ces secrets, l'application refuse de démarrer ; les tests n'en ont pas besoin.

Consentement bancaire en local (HTTPS sur 8443, l'URL de retour déclarée chez Enable Banking) : générer une
fois le certificat auto-signé (commande `keytool` en tête de `backend/src/main/resources/application-local.yaml`,
dossier `backend/local-tls/` ignoré par git), lancer avec le profil `local`
(`./mvnw spring-boot:run -Dspring-boot.run.profiles=local`), puis ouvrir
`https://localhost:8443/api/consents/start` et accepter l'avertissement du certificat.

## Secrets

Aucun secret dans le dépôt. En local, les clés Enable Banking et la configuration sensible sont dans
`enable-banking.properties` et `.env`, ignorés par git. En production, ils sont lus dans AWS SSM Parameter Store.

Aucune donnée bancaire réelle dans le code, les tests ou les logs : fixtures inventées uniquement.

## Façon de travailler

- **GitHub Flow** : `main` toujours déployable, une branche par ticket (`<type>/budget-mgmt-<n°>-<sujet>`),
  fusion par PR en rebase une fois la CI verte.
- **Commits** : `type(budget-mgmt-<n°>) <gitmoji>: description` en anglais, puis `Refs #<n°>` ou `Closes #<n°>`.
  Exemple : `feat(budget-mgmt-34) ✨: add passkey authentication`.

## Documentation

- [Contexte et roadmap](docs/Suivi%20des%20transactions%20bancaires%20contexte%20et%20roadmap.md)
- [Résultats du spike Enable Banking](docs/SPIKE-RESULTATS.md)
- [Procédure de démarrage du dépôt](docs/PROCEDURE-DEMARRAGE.md)
- [Stratégie de tests et de sauvegarde](docs/STRATEGIE-TESTS-SAUVEGARDE.md)
- [Procédure de version](docs/PROCEDURE-VERSION.md)
- [Création et sécurisation du compte AWS](docs/PROCEDURE-COMPTE-AWS.md)
