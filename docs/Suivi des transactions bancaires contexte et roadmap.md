# Suivi des transactions bancaires : contexte et roadmap

Projet personnel de TOTO · Document de cadrage · Mis à jour le 30 novembre 2026

> **En bref** : une appli web personnelle qui récupère mes transactions La Banque Postale via Enable Banking, les catégorise et m’alerte par email et notification. Spring Boot et Angular PWA, hébergée sur une seule instance AWS à Stockholm décrite en Terraform, pour 10 à 15 € par mois.

### Décisions clés

| Sujet | Décision |
| --- | --- |
| Accès bancaire | Enable Banking, mode restreint gratuit |
| Stack | Spring Boot 4, Maven, PostgreSQL, Angular PWA |
| Hébergement | AWS Stockholm, une instance EC2 t4g.small, Terraform |
| Secrets | Parameter Store |
| Nom de domaine | Acheté et géré via AWS Route 53 |
| Authentification | Passkeys via Spring Security, sur téléphone et ordinateur, avec codes de secours |
| Alertes | Récap hebdomadaire, budget à 80 %, dépense inhabituelle, abonnements ; par email et notification |
| Budget | 10 à 15 € par mois |
| Temps disponible | Environ 10 h par semaine |
| Code et CI | GitHub (dépôt privé) et GitHub Actions |

### Prochaines actions

1. Créer le compte Enable Banking et lier le compte La Banque Postale (spike, phase 0).
2. Créer le compte AWS, sécuriser l’accès par double authentification et poser une alerte de budget.
3. Valider les points de la section 9 avant de figer le modèle de données.

### Sommaire

- 1. Contexte et objectifs
- 2. Périmètre
- 3. Fondations et architecture core (dont déploiement sur AWS)
- 4. Accès aux données bancaires
- 5. Modèle de données et catégorisation
- 6. Alertes et analyses
- 7. Sécurité
- 8. Roadmap
- 9. Risques et points à vérifier
- 10. Décisions ouvertes

## 1. Contexte et objectifs

Application personnelle de suivi des transactions d’un compte La Banque Postale, d’abord avec un seul compte, puis évolutive vers plusieurs comptes et plusieurs banques. Des outils existent déjà (Finary, Firefly III, Actual Budget), mais le projet est construit volontairement.

**Motivations**

- Garder la main sur ses données.
- Disposer d’un outil sur mesure.
- Ne pas payer d’abonnement.
- Le plaisir de le construire.

**Objectifs**

- Comprendre rétrospectivement où part l’argent : catégorisation, budgets, récapitulatifs.
- Être prévenu : alertes par email et notification sur téléphone.
- Poser une base évolutive vers le multi-comptes puis le multi-banques.

Usage strictement personnel : un seul utilisateur, deux appareils (téléphone Android et ordinateur).

## 2. Périmètre

**MVP (phases 0 à 2)**

- Synchronisation planifiée des transactions et stockage.
- Catégorisation par règles, avec correction manuelle.
- Consultation via une PWA.
- Récapitulatif hebdomadaire et alerte à 80 % d’un budget, par email puis notification push.

**Ensuite**

- Phase 3 : abonnements, charges fixes, dépenses inhabituelles.
- Phase 4 : plusieurs comptes, puis plusieurs banques.

**Hors périmètre**

- Initiation de paiements ou de virements.
- Distribution à d’autres utilisateurs.
- Catégorisation par IA (éventuellement plus tard, avec attention à la confidentialité des libellés).
- Kubernetes (évolution possible plus tard, voir « Pipeline CI/CD »).

## 3. Fondations et architecture core

&#91;image: image.png\]

&#91;embedded content: architecture détaillée · AWS Stockholm, une instance EC2\]

Le backend Spring Boot est le seul composant qui parle à Enable Banking ; vos appareils n’atteignent que CloudFront et l’API en HTTPS.

- **Backend** : Java, Spring Boot 4, Maven 3.
- **Base de données** : PostgreSQL, chiffrée au repos.
- **Front** : Angular en PWA, pour couvrir Android et ordinateur avec une seule base de code.
- **Traitement** : tâche planifiée Spring, une à quelques synchronisations par jour. Pas de système de messagerie ni de Spring Batch à ce stade : les volumes sont minuscules. Le code est structuré en événements internes pour pouvoir ajouter un broker plus tard.
- **Fiabilité des synchronisations** : rejouables sans doublon (déduplication par identifiant de transaction fourni par la banque), avec l’état de chaque synchronisation (réussie ou échouée) conservé en base.
- **Hébergement** : AWS, région Stockholm (`eu-north-1`, imposée par le compte de projet AWS, voir `PROCEDURE-COMPTE-AWS.md`), sur une seule instance EC2 qui tourne en continu (détail dans « Déploiement sur AWS » ci-dessous). Le planificateur de Spring fonctionne donc tel quel.
- **Secrets** : AWS Systems Manager Parameter Store (paramètres chiffrés), plutôt que Vault, trop lourd à héberger et maintenir pour un projet solo.
- **Abstraction bancaire** : un format interne de transaction indépendant de la banque, avec un adaptateur par banque, pour que l’ajout d’une banque ne touche pas au reste de l’application.
- **Principe de mise en ligne** : développer et tester en local, ne mettre en ligne qu’avec l’authentification en place.

### Déploiement sur AWS

**Choix retenu** : une seule instance EC2 en région Stockholm, plutôt qu’une architecture serverless (une base PostgreSQL managée sortirait du budget). Motivation : apprendre AWS pour un coût maîtrisé.

- **Infrastructure en code** : Terraform. Toute l’infrastructure est décrite en code, versionnée, et peut être détruite puis recréée en une commande. L’état Terraform est stocké dans un bucket S3 dédié.
- **Instance** : EC2 Graviton (ARM), t4g.small avec 2 Go de mémoire, nécessaires pour faire tourner Spring Boot et PostgreSQL ensemble. JVM réglée au plus juste.
- **Conteneurs** : backend Spring Boot et PostgreSQL dans Docker, orchestrés par Docker Compose sur l’instance.
- **Réseau** : VPC dédié, groupe de sécurité qui n’ouvre que le HTTPS. Pas de port SSH ouvert : l’administration passe par Session Manager.
- **API en HTTPS** : reverse proxy sur l’instance (Caddy ou Nginx) avec certificat automatique.
- **Nom de domaine** : acheté et géré via Route 53, zone DNS décrite en Terraform. Nécessaire au HTTPS et aux passkeys, qui sont liées au domaine.
- **Front** : Angular PWA en fichiers statiques sur S3, servie par CloudFront en HTTPS.
- **Base de données** : PostgreSQL en conteneur, sur un disque EBS chiffré.
- **Sauvegardes** : export quotidien de la base vers S3 (chiffré, avec durée de conservation), plus des instantanés du disque. Test de restauration régulier.
- **Secrets** : Parameter Store, lu par l’instance via son rôle IAM, sans clé stockée sur la machine.
- **Emails d’alerte** : Amazon SES.
- **Surveillance** : CloudWatch, avec une alarme si l’instance tombe ou si une synchronisation échoue.
- **Coûts** : alerte AWS Budgets dès le premier jour.
- **Sécurité du compte AWS** : double authentification sur le compte racine, qui n’est jamais utilisé au quotidien ; un utilisateur dédié avec double authentification pour le travail courant.
- **Code et intégration continue** : dépôt GitHub privé, GitHub Actions pour le build, les tests et le déploiement Terraform.

**Budget** : environ 10 à 15 € par mois. La t4g.small coûte environ 13 $ par mois à la demande, moins avec un engagement d’un an ; s’y ajoutent le disque, l’adresse IPv4 publique et quelques centimes pour S3, SES et CloudWatch, plus le prix annuel du domaine et un petit coût mensuel pour la zone DNS. Un compte AWS créé aujourd’hui reçoit jusqu’à 200 $ de crédits utilisables pendant 6 mois.

**Limite assumée** : une seule machine signifie pas de haute disponibilité. Une panne interrompt l’application et les alertes, mais Terraform et les sauvegardes permettent de tout reconstruire.

### Pipeline CI/CD

GitHub Actions construit, teste et déploie sans Kubernetes : Docker Compose suffit pour trois conteneurs sur une seule machine.

1. À chaque push : compilation, tests et construction des images Docker du backend.
2. Les images sont poussées dans un registre (Amazon ECR ou celui de GitHub).
3. Le front Angular est déposé sur S3, puis le cache CloudFront est invalidé.
4. GitHub Actions demande à l’instance EC2, via Session Manager, de récupérer les nouvelles images et de relancer Docker Compose. Aucun port SSH n’est ouvert.
5. Terraform tourne dans un pipeline séparé, uniquement quand l’infrastructure change.

**Pourquoi pas Kubernetes** : un cluster managé (EKS) coûterait à lui seul plusieurs fois le budget mensuel, et même une version légère (k3s) consommerait une bonne part des 2 Go de l’instance. Kubernetes reste une piste d’évolution possible si le projet grossit : les images Docker seront déjà prêtes.

## 4. Accès aux données bancaires

**Options écartées**

- API directe de La Banque Postale : réservée aux prestataires agréés, avec certificats eIDAS. Hors de portée d’un développeur solo.
- Plaid : l’environnement de développement gratuit a été supprimé en juin 2024 et, pour l’Europe, seuls des plans sur mesure sont proposés. À confirmer auprès de Plaid, mais peu adapté.
- Powens : tarification sur devis, pas de production par défaut. Peu adapté à un usage solo gratuit.

**Option retenue : Enable Banking**

- Mode restreint gratuit, avec de vraies données, limité aux comptes que l’on lie soi-même.
- La Banque Postale figure dans la documentation France d’Enable Banking.
- Parcours de connexion : redirection dans le navigateur, identifiant à 10 chiffres, pas de bascule automatique vers l’application mobile ; authentification forte typiquement via l’application de la banque.
- Consentement : 180 jours au maximum selon la réglementation, parfois moins selon la banque. L’application lit la date d’expiration et prévient avant, sinon la synchronisation s’arrête silencieusement.
- Fraîcheur : quelques heures suffisent pour tous les cas d’usage. L’accès en arrière-plan est limité à un petit nombre de synchronisations par jour (de l’ordre de 4, à vérifier).
- Données fournies : montant, dates, sens crédit ou débit, libellé libre, contrepartie, code commerçant (souvent absent), code de transaction. Pas de catégorie prête à l’emploi.

**Plan B** : import manuel de fichiers CSV ou OFX depuis l’espace client.

## 5. Modèle de données et catégorisation

- **Transaction** : la donnée brute de la banque reste intacte. La catégorie attribuée est stockée à part, avec son origine (règle automatique ou correction manuelle). On peut ainsi rejouer les règles sans perdre les corrections.
- **Catégorie** : hiérarchie facultative (une catégorie peut avoir un parent). Au début, on n’utilise que le niveau du bas, sans migration à prévoir ensuite.
- **Règle** : déclencheurs (le libellé contient…, le montant dépasse…) et action (affecter une catégorie), avec une priorité, liées à un identifiant de catégorie stable et non à son nom. Inspiration : le moteur de règles de Firefly III (le modèle, pas le code ; vérifier la licence en cas de reprise).
- **Budget** : rattaché à une catégorie et une période.
- **Virements internes** : catégorie spéciale exclue de tous les calculs de dépenses. Reconnaissance en cascade : IBAN de la contrepartie s’il est fourni, sinon règle sur le libellé. Les comptes d’épargne (livrets) devront aussi être liés pour que ces virements soient reconnus.
- **Charges fixes** : catégorie distincte des abonnements (loyer, assurances, impôts mensualisés, électricité…).

## 6. Alertes et analyses

**Alertes souhaitées**

- Récapitulatif hebdomadaire : total dépensé la semaine passée et principale catégorie de dépense. Les charges fixes sont séparées des dépenses variables pour que le récapitulatif reste lisible.
- Alerte à 80 % du budget d’une catégorie (par exemple les courses).
- Alerte de dépense inhabituelle (voir ci-dessous).
- Alerte à l’apparition d’un nouvel abonnement ou à une hausse de prix.

**Canaux** : email et notification push sur Android (PWA installée).

**Dépense inhabituelle**

- Mode relatif par catégorie, avec un plancher minimal en euros.
- Valeurs de départ à calibrer sur les vraies données : plancher d’environ 50 €, montant supérieur à environ 3 fois le montant typique (médiane) de la catégorie.
- Garde-fous : exclusion des charges fixes, des virements internes et des abonnements connus ; pas d’alerte relative tant que la catégorie a trop peu d’historique ; bouton « ce n’était pas inhabituel » pour ajuster.

**Abonnements et charges fixes**

- Un seul mécanisme de détection de récurrence : même commerçant normalisé, intervalle régulier, montant stable à une tolérance près, au moins deux occurrences.
- La catégorie décide ensuite : abonnement ou charge fixe.
- Sorties : liste des abonnements, coût mensuel total (les abonnements annuels ramenés au mois), alerte de nouveauté ou de hausse de prix.
- Les détections sont des suggestions que l’on valide ou ignore ; les choix sont mémorisés.
- Limite : un abonnement annuel n’est détectable que si l’historique remonte à plus de 12 mois.

## 7. Sécurité

- **Authentification de l’application** : passkeys, une par appareil (téléphone et ordinateur), gérées directement par Spring Security (support WebAuthn natif), sans service externe. Cognito reste une piste d’apprentissage optionnelle, branchable plus tard via OpenID Connect. Pas de procédure de type « mot de passe oublié par email », qui contournerait les passkeys.
- **Récupération** : toujours au moins deux passkeys actives. En complément, une série de codes de secours à usage unique, conservés hors ligne (imprimés ou dans un gestionnaire de mots de passe).
- **Secrets et données** : secrets dans le service géré AWS, base chiffrée, données hébergées dans l'UE (région Stockholm).
- **RGPD** : usage strictement personnel, contrainte légère. À reconsidérer si d’autres personnes utilisaient l’application.

## 8. Roadmap

Base de calcul : 2 h par jour, 5 jours par semaine, soit environ 10 h par semaine, avec ajustement possible quand du temps libre se présente. Les durées sont des ordres de grandeur avec une marge d’environ 50 %.

| Phase | Durée | Contenu |
| --- | --- | --- |
| 0. Spike | 1 semaine | Compte Enable Banking, liaison du compte, lecture des données brutes de La Banque Postale |
| 1a. Socle local | 3 à 4 semaines | Modèle de données, adaptateur La Banque Postale, synchronisation sans doublon, catégorisation par règles. Premier récap par email possible. |
| 1b. Interface et mise en ligne | 4 à 5 semaines | PWA Angular, infrastructure AWS Stockholm en Terraform (EC2, S3 et CloudFront, sauvegardes, surveillance), passkeys, secrets |
| 2. Alertes | 3 à 4 semaines | Récap hebdomadaire, budgets à 80 %, email puis notification push |
| 3. Analyses | 3 à 4 semaines | Abonnements, charges fixes, dépenses inhabituelles |
| 4. Extension | À planifier | Plusieurs comptes, puis plusieurs banques |

Environ 3 mois pour une version utile (phases 0 à 2), 4 à 5 mois avec la phase 3.

## 9. Risques et points à vérifier

**À vérifier lors du spike (phase 0)**

- Les types de comptes accessibles (compte courant, livrets).
- La profondeur d’historique des transactions.
- La durée exacte du consentement avant ré-authentification.
- La qualité des libellés et la présence d’un code commerçant.
- La présence de l’IBAN de la contrepartie dans les virements.
- Le nombre réel de synchronisations autorisées par jour.

**Risques**

- Dépendance à un tiers : conditions, disponibilité ou offre gratuite d’Enable Banking susceptibles de changer. Atténuation : abstraction bancaire et plan B en import CSV.
- Expiration du consentement non détectée : prévoir une alerte dédiée.
- Durée de l’authentification et du déploiement AWS, souvent sous-estimée.
- Qualité de la catégorisation, qui conditionne la confiance dans toutes les alertes.
- Maintenance croissante avec le nombre de banques (un consentement par banque).
- Régularité sur la durée, avec prévision de semaines creuses.

## 10. Décisions ouvertes

- Stratégie de test et de sauvegarde de la base.
- Surveillance : comment être prévenu quand une synchronisation échoue.
