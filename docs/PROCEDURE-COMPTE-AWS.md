# Procédure de création et de sécurisation du compte AWS — budget-management

2026-12-15 · ticket #22

À faire **avant toute création de ressource**. Tout se fait à la main dans la console : aucune ressource n'est créée par code.

Rien de ce qui suit ne va dans le dépôt : ni identifiant de compte, ni email, ni codes de secours, ni clé d'accès.
Masquer les informations personnelles sur toute capture d'écran partagée.

## Choix retenus

- **Free plan** : aucune facturation possible, 6 mois ou jusqu'à épuisement des crédits (100 $ au départ). Passer au
  Paid plan **avant la fin** pour garder l'application en ligne (délai de 90 jours après l'expiration, sinon fermeture
  du compte). Ne pas cliquer sur « Mettre à niveau le plan » avant d'en avoir besoin.
- **Un seul compte** : pas d'AWS Organizations ni d'IAM Identity Center. Rejoindre Organizations fait passer le compte
  en Paid plan et fait perdre les crédits du Free Tier.
- **Région** : Stockholm (`eu-north-1`), **imposée par le projet**. La nouvelle inscription fixe la région du projet
  selon le pays de l'adresse (seules Ohio, Stockholm et Sydney sont proposées) et y héberge toutes les ressources
  régionales ; Paris n'est pas possible. Données dans l'UE, environ 30 ms de latence en plus depuis la France.
  La région du projet est visible dans « Paramètres AWS » → Projects → Additional info. IAM, la facturation et
  AWS Budgets sont globaux.

## Le modèle de la nouvelle inscription AWS

L'inscription crée un **compte de projet** (« New Project » en haut à droite de la console) qui appartient à un
**AWS Builder ID**, lui-même connecté via **Google** :

- **pas d'utilisateur racine utilisable** : la connexion « utilisateur racine » avec l'email du compte répond
  « Ces informations de connexion ne correspondent à aucun compte AWS » ;
- **les personnes se connectent avec leur Builder ID** ; les utilisateurs IAM sont réservés aux accès programmatiques
  (bandeau affiché dans IAM → Utilisateurs) ;
- la sécurité du compte repose donc sur **le Builder ID et le compte Google**.

## 1. Créer le compte

1. Sur aws.amazon.com, « Créer un compte », puis « Continue with Google » avec son compte Google habituel.
2. Choisir le **Free plan** ; carte bancaire demandée pour vérifier l'identité, sans débit en Free plan.
3. Le questionnaire d'accueil « Que souhaitez-vous créer ? » ne crée rien : cliquer directement sur
   « Terminé : accéder à la console de gestion AWS ».
4. Vérifier le plan : menu en haut à droite (« New Project ») → « Statut du plan gratuit » (crédits et jours restants).

## 2. Sécuriser le Builder ID

Menu en haut à droite → **Profil** → **Manage profile** → **Sécurité** :

1. **Enregistrer un appareil** MFA (Google Traduction l'affiche parfois « Économisez un appareil ») ; AWS redemande
   la connexion : « Continue with Google » avec le **même** compte (une autre méthode créerait un autre Builder ID),
   puis cliquer de nouveau sur « Enregistrer un appareil ».
2. Premier appareil : **Authenticator app** (ex. Duo Mobile, codes TOTP à 6 chiffres).
3. Second appareil : **Security key or other device** → « Utiliser un téléphone ou une tablette » → scanner le QR code
   avec le téléphone (Bluetooth activé) → passkey validée par empreinte ou code PIN.
4. **Adresse email de récupération**, différente de l'adresse Google.

## 3. Sécuriser le compte Google

Sur myaccount.google.com → **Sécurité** → **Validation en deux étapes** :

1. Validation en deux étapes **activée**.
2. Au moins une **passkey** (clés d'accès), et l'invite Google sur le téléphone.
3. **Codes de secours** générés et rangés dans le gestionnaire de mots de passe ou imprimés.

## 4. Surveiller les coûts dès le premier jour

Le compte de projet en Free plan n'a qu'une gestion des coûts **allégée** : Explorateur de coûts, Offre gratuite et
Budgets. **Cost Anomaly Detection n'est pas disponible** (page « error.not.found.message.lite ») : à activer après
le passage au Paid plan.

**AWS Budgets** → « Créer un budget » → « Personnaliser (avancé) » → « Budget de coût » :

1. Budget **mensuel**, récurrent, fixe, **15 $** ; regroupement « Coûts non pondérés » (par défaut).
   Nom retenu : `budget-management-montly` (coquille conservée, sans conséquence).
2. **Exclure les crédits** : « Options de portée » → « Filtrer des dimensions de coût AWS spécifiques » →
   Dimension « Type de frais » → « Excludes » → « Credit » → **« Appliquer le filtre »**. Sans ce filtre, les crédits
   annulent les coûts et aucune alerte ne se déclenche pendant le Free plan.
3. Quatre alertes email : coût **réel** à 50 %, 80 % et 100 %, coût **prévu** à 100 %.
4. Étape « Attacher des actions » : ne rien ajouter (les actions peuvent couper des ressources).
5. **Vérifier l'adresse email** : obligatoire pour les destinataires ajoutés depuis le 30/09/2026, sinon aucune
   alerte n'est envoyée.
   - Détails du budget → section « Email verification » → envoyer la vérification.
   - Ouvrir d'abord la console AWS **dans le même navigateur** (« Continue with Google »), puis cliquer sur
     « Verify email » dans l'email ; sans session ouverte, le lien mène à la connexion classique (racine/IAM), inutilisable.
   - Contrôle : « 1/1 email verified », statut « Verified ».
6. **Crédits** : noter le montant et la date de fin du Free plan (menu « New Project » → « Statut du plan gratuit »),
   et consulter une fois par mois.

## Reste à vérifier

- **AWS CLI** : connexion avec le Builder ID, sans clé d'accès permanente (à traiter au #23).
- **Cost Anomaly Detection** : à activer après le passage au Paid plan (moniteur « Services AWS », alerte email à 5 $).
- **Utilisateurs IAM** : seulement pour un accès programmatique (CI), avec des droits minimaux ; la CI passera par
  OIDC sans clé (#33).

## Liste de vérification

- [ ] Compte créé en Free plan, plan vérifié (crédits et jours restants)
- [ ] Builder ID : MFA par application d'authentification et passkey, email de récupération
- [ ] Google : validation en deux étapes, passkey, codes de secours rangés
- [ ] Budget mensuel de 15 $, crédits exclus, quatre alertes, email vérifié (« 1/1 email verified »)
- [ ] Date de fin du Free plan notée dans l'agenda, avec un rappel un mois avant
