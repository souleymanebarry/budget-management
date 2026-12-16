# AGENTS.md

Ce fichier guide les agents de code (Claude Code, Codex, Cursor…) dans ce dépôt. Sources détaillées, à relire en cas de doute :
- `docs/Suivi des transactions bancaires contexte et roadmap.md` : cadrage, architecture, roadmap ;
- `docs/SPIKE-RESULTATS.md` : constats du spike Enable Banking (phase 0).

## Le projet

Application web **personnelle** (un seul utilisateur, deux appareils : Android et ordinateur) qui récupère les transactions
d'un compte courant La Banque Postale via **Enable Banking**, les catégorise et envoie des alertes par email et notification push.

- **MVP (phases 0 à 2)** : synchro planifiée et stockage, catégorisation par règles avec correction manuelle, PWA de consultation,
  récap hebdomadaire et alerte à 80 % d'un budget.
- **Ensuite** : phase 3 (abonnements, charges fixes, dépenses inhabituelles), phase 4 (multi-comptes puis multi-banques).
- **Hors périmètre** : initiation de paiements ou virements, autres utilisateurs, catégorisation par IA, Kubernetes.

## Phase en cours : phase 1, construction de l'application

Le spike Enable Banking (phase 0) est terminé : **Go** (2026-12-02). Le dépôt part d'un squelette Spring Boot
(`com.barry.budgetmanagement`).
- **1a. Socle local** : modèle de données, adaptateur La Banque Postale, synchro sans doublon, catégorisation par règles,
  premier récap par email.
- **1b. Interface et mise en ligne** : PWA Angular, infra AWS en Terraform, passkeys, secrets.

## Structure du dépôt

Un seul dépôt, des dossiers indépendants (pas de build Maven commun) :

```
backend/    Spring Boot (Maven) : pom.xml, mvnw, src/
docs/       cadrage, roadmap, résultats du spike
```

À venir : `frontend/` (Angular PWA, build npm séparé), `infra/` (Terraform), `.github/workflows/` (CI/CD).
Le front n'est pas embarqué dans le jar : il est déployé à part sur S3 + CloudFront.

## Commandes

Backend, depuis `backend/` :

```bash
./mvnw clean verify          # build + tests
./mvnw test                  # tests seuls
./mvnw spring-boot:run       # lancer l'application en local
```

Java 25, Spring Boot 4.2, Maven (wrapper fourni). Config dans `backend/src/main/resources/application.yaml`.

## Architecture cible

- **Backend** : Spring Boot 4, Maven, PostgreSQL (chiffrée au repos), migrations **Liquibase** (pas Flyway).
  Seul composant qui parle à Enable Banking.
- **Front** : Angular en PWA (une seule base de code pour Android et ordinateur), servie par S3 + CloudFront.
- **Traitement** : tâche planifiée Spring. Pas de broker ni de Spring Batch ; code structuré en **événements internes**
  pour pouvoir ajouter un broker plus tard.
- **Abstraction bancaire** : format interne de transaction indépendant de la banque, **un adaptateur par banque**.
  L'ajout d'une banque ne doit rien toucher hors de son adaptateur.
- **Hébergement** : AWS Stockholm (`eu-north-1`, région imposée par le compte de projet), une seule EC2 t4g.small (ARM, 2 Go) avec Docker Compose (backend + PostgreSQL),
  reverse proxy Nginx (Let's Encrypt via Certbot), aucun port SSH (Session Manager). Infra 100 % Terraform, état dans S3.
- **Secrets** : en local `enable-banking.properties` et `.env` ; en production AWS SSM Parameter Store, lu via le rôle IAM
  de l'instance. Jamais de secret dans le code ni dans le dépôt.
- **Auth** : passkeys via le support WebAuthn natif de Spring Security, au moins deux passkeys + codes de secours.
  Pas de « mot de passe oublié » par email.
- **Emails** : Amazon SES. **Surveillance** : CloudWatch. **CI/CD** : GitHub Actions (build, tests, images Docker
  publiées sur **GHCR** pour ne pas dépendre d'AWS,
  déploiement via Session Manager ; Terraform dans un pipeline séparé).
- **Contraintes** : budget 10 à 15 €/mois, environ 10 h/semaine. Rester simple, pas de haute disponibilité.
- **Mise en ligne** : développer et tester en local ; ne rien exposer en ligne avant que l'authentification soit en place.

## Stack technique retenue

| Domaine | Choix |
|---|---|
| Backend | Java 25, Spring Boot 4.2, Maven |
| Persistance | PostgreSQL, Spring Data JPA, Liquibase |
| Client Enable Banking | `RestClient` de Spring, JWT signé avec Nimbus JOSE + JWT |
| Tests | JUnit 5, Testcontainers (PostgreSQL), WireMock (Enable Banking) |
| Email | Mailpit en local, Amazon SES en production |
| Authentification | Spring Security WebAuthn (passkeys) |
| Front | Angular PWA, Web Push avec clés VAPID |
| Déploiement | Docker, Docker Compose, Nginx + Certbot, images sur GHCR |
| Infra | Terraform, AWS Stockholm (EC2, S3, CloudFront, Route 53, SES, CloudWatch, Parameter Store) |
| CI/CD | GitHub Actions, accès AWS par OIDC (aucune clé AWS dans GitHub) |

## Modèle de données (principes)

- **Transaction** : la donnée brute de la banque reste intacte. La catégorie attribuée est stockée à part, avec son
  origine (règle ou correction manuelle), pour pouvoir rejouer les règles sans perdre les corrections.
- **Catégorie** : hiérarchie facultative (parent), seul le niveau du bas est utilisé au début.
- **Règle** : déclencheurs + action, avec priorité, liée à l'**identifiant** stable de la catégorie (pas à son nom).
- **Budget** : catégorie + période.
- **Virements internes** : catégorie spéciale exclue de tous les calculs de dépenses.
- **Charges fixes** : catégorie distincte des abonnements.

## Règles issues du spike (à respecter dans le code)

- **Compte** : seul le compte courant (`CACC`) est accessible ; les livrets sont hors périmètre de l'API.
- **Clé du compte** : `identification_hash`, stable entre consentements. L'`uid` change à chaque session :
  ne jamais l'utiliser comme clé en base.
- **Historique** : 90 jours maximum (`date_from` plus ancienne → HTTP 422 `WRONG_TRANSACTIONS_PERIOD`).
  Tout conserver en base dès le premier jour. Amorçage antérieur possible par import CSV ponctuel.
- **Synchro** : environ 4 par jour (toutes les 6 h) + bouton « actualiser » ; **fenêtre glissante de 7 jours**
  à chaque appel (des `BOOK` apparaissent le lendemain avec une `booking_date` passée), jamais à partir de la
  dernière date connue. Suivre la `continuation_key` si présente.
- **Dédoublonnage** :
  - `BOOK` : dédoublonnées par `entry_reference` (stable entre appels, jours et consentements) ;
  - `PDNG` et `OTHR` : pas de référence, impossibles à relier à leur `BOOK` → **supprimées et réinsérées à chaque synchro** ;
  - le contenu (date, montant, sens, libellé) ne peut pas servir de clé : il existe des doublons légitimes.
- **HTTP 429** : attendre la synchro suivante, sans erreur bloquante. Alerte si aucune synchro réussie depuis 24 h.
- **Échecs** : connecteur `beta` → nouvelle tentative, alerte, aucune perte de données ; état de chaque synchro conservé en base.
- **Solde** : un seul solde `XPCD`, sans date → l'horodater avec l'heure de la synchro.
- **Dates** : seule la `booking_date` est fournie.
- **Alertes** : déclenchées **uniquement sur les `BOOK`** ; les `PDNG` comptent dans l'affichage des budgets à titre indicatif.
- **Consentement** : 180 jours, renouvellement manuel. Stocker `valid_until`, rappel email + Web Push 14 jours avant.
  Un renouvellement anticipé ne coupe pas l'accès (l'ancienne session reste valide).
- **Catégorisation** : données pauvres (ni MCC, ni nom ni IBAN de contrepartie, ni code d'opération).
  Tout repose sur le libellé, le montant, le sens et la date :
  1. normaliser le libellé (concaténer les lignes de `remittance_information[]`, retirer dates, chiffres, références) ;
  2. règles par mots-clés sur le libellé normalisé, combinables avec le type d'opération (premiers mots :
     `ACHAT CB`, `PRELEVEMENT DE`, `VIREMENT DE/POUR`…), le sens et une plage de montant ;
  3. proposer une règle à partir de chaque correction manuelle ;
  4. abonnements et charges fixes détectés par récurrence (libellé normalisé + montant proche + intervalle régulier).
  Pas d'apprentissage automatique.
- **Adaptateur La Banque Postale** : y isoler la concaténation des libellés, l'extraction du type d'opération et la
  correspondance des statuts, pour garder le format interne indépendant de la banque.

## Risques relevés

- Connecteur La Banque Postale `beta` chez Enable Banking : pannes ou changements possibles.
- Dépendance à Enable Banking (conditions, offre gratuite) : atténuée par l'abstraction bancaire et le plan B CSV/OFX.
- Limite de synchros non observée sur 5 jours (468 appels, aucun `429`), mais la banque peut l'appliquer plus tard sans prévenir.
- Expiration du consentement non détectée → la synchro s'arrête silencieusement : alerte dédiée obligatoire.
- Paiements via un intermédiaire : le libellé affiche l'intermédiaire, pas le commerçant ; correction manuelle fréquente.
- Rapprochement exact solde / transactions impossible (solde prévisionnel seul, sans date).
- La qualité de la catégorisation conditionne la confiance dans toutes les alertes.

## Glossaire des codes (ISO 20022 / DSP2 / Enable Banking)

| Champ | Code | Signification |
|-------|------|---------------|
| `status` | `BOOK` | comptabilisée, définitive, avec `entry_reference` stable |
| `status` | `PDNG` | en attente, sans référence ; libellé ou montant peuvent changer |
| `status` | `OTHR` | autre ; ici opération programmée datée dans le futur, sans référence |
| `status` | `INFO` · `SCHD` · `HOLD` · `CNCL` · `RJCT` | information · programmé · bloqué · annulé · rejeté (non vus) |
| `credit_debit_indicator` | `CRDT` / `DBIT` | entrée / sortie d'argent |
| `balance_type` | `XPCD` | solde prévisionnel (seul fourni) |
| `balance_type` | `CLBD` · `ITBD` · `ITAV` · `OPBD` | comptable fin de journée · comptable en cours · disponible en cours · d'ouverture (non vus) |
| `cash_account_type` | `CACC` · `SVGS` · `CARD` | compte courant (seul accessible) · épargne · carte |
| `usage` | `PRIV` / `ORGA` | particulier / entreprise |
| auth | `REDIRECT` | consentement validé sur le site de la banque puis redirection |
| terme | DSP2 (PSD2) | directive européenne sur les services de paiement : impose aux banques d'ouvrir l'accès aux comptes à des tiers agréés, avec le consentement du client (180 jours max., renouvelable) |
| terme | ASPSP | *Account Servicing Payment Service Provider* : la banque qui tient le compte (ici La Banque Postale) ; `GET /aspsps` liste les banques disponibles chez Enable Banking |
| terme / `psu_type` | PSU | *Payment Service User* : le titulaire du compte qui donne son consentement ; `psu_type` = `personal` (particulier) ou `business` (entreprise) |

## Règles de sécurité (impératives)

- **Ne jamais lire, afficher, copier ni commiter de fichier `.pem`.**
- **Aucune donnée bancaire réelle** dans le dépôt, les tests ou les logs : ni IBAN, ni montant, ni libellé réel, ni
  identifiant de session ou de compte. Fixtures **inventées** uniquement. Les sorties du spike (`spike-output/`) restent hors du dépôt.
- **Secrets hors du code** : `enable-banking.properties` et `.env` en local (ignorés par git), puis AWS Parameter Store en production.
- Pas de commit sans demande explicite.

## Commits

- Format : `type(budget-mgmt-<n°>) <gitmoji>: description` en anglais, 72 caractères maximum, puis `Refs #<n°>`
  (ou `Closes #<n°>`) dans le corps. Exemple : `feat(budget-mgmt-34) ✨: add passkey authentication`.
- Préfixe du projet : `budget-mgmt`. Tickets : GitHub Issues du dépôt `budget-management`.
- Sans ticket (rare, à valider) : `chore 🎉: initialize Spring Boot project`.
- Pour préparer des commits : utiliser l'agent `commit-organizer`, présenter son plan, et n'exécuter qu'après validation.
- Fichiers de secrets à ne jamais lire ni commiter : `*.pem`, `.env*`, `enable-banking.properties`.
- **Aucune ligne `Co-Authored-By` (ni autre mention d'un agent ou d'une IA) dans les messages de commit.**
- **Aucune mention d'un agent ou d'une IA (ex. « Generated with Claude Code ») dans les titres et descriptions de pull request.**

## Préférences

- Répondre en français, de façon courte.
- IDE : IntelliJ IDEA.
