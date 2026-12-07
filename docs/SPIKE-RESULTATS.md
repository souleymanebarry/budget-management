# Résultats du spike Enable Banking (La Banque Postale)

> Ne noter ici que des constats anonymisés : comptages, dates, noms de champs, taux de présence.
> Jamais d'IBAN complet, de montant, de libellé réel ni d'identifiant de session ou de compte.

- Date du consentement (`auth` + `session`) : ____
- `maximum_consent_validity` annoncé par `aspsps` : 15552000 s = 180 jours (constaté le 2026-12-01)
- Connecteur La Banque Postale : `beta: true` chez Enable Banking, authentification `REDIRECT` (personal et business)

## Synthèse

| # | Question | Attendu | Commande | Où lire | Résultat | Verdict | Impact sur l'application |
|---|----------|---------|----------|---------|----------|---------|--------------------------|
| 1 | Types de comptes accessibles | compte courant + livret(s) | `session <code>` | `cash_account_type`, `product` de chaque compte | 1 seul compte : courant (`CACC`, EUR, `PRIV`), aucun livret | ⚠️ | ne suivre que le compte courant ; les livrets sont hors périmètre de l'API |
| 2 | Profondeur d'historique | 90 jours minimum, souvent plus au 1er appel | `transactions <uid>` puis `transactions <uid> 2020-01-01` | « plus ancienne date » | 90 j maximum : défaut = 90 j, `date_from` plus ancienne refusée (HTTP 422) | ⚠️ | aucun rattrapage au-delà de 90 j : synchroniser au moins tous les 90 j et tout conserver en base |
| 3 | Durée du consentement | ≤ 180 jours | `aspsps`, `auth`, `session` | `maximum_consent_validity`, `valid_until` | annoncé : 180 j · demandé : 180 j · accordé : 180 j (`valid_until` 2027-05-30T14:33:59Z) | ✅ | |
| 4 | Qualité des libellés + code commerçant | libellés exploitables, MCC rare | `transactions <uid>` | `remittance_information[]`, `merchant_category_code`, `creditor.name` | libellé 128/128, structuré et exploitable · MCC 0/128 · nom contrepartie 0/128 · code opération 0/128 | ⚠️ | catégorisation par règles sur le libellé : faisable (39 libellés distincts) |
| 5 | IBAN de la contrepartie dans les virements | présent sur une partie des virements | `transactions <uid>` | `creditor_account.iban`, `debtor_account.iban` | 0/128 (sur 90 j, 12 crédits et 116 débits) | ❌ | identifier virements et abonnements par le libellé seulement |
| 6 | Synchronisations autorisées par jour | environ 4 | `transactions <uid> <J-7>` répété | `calls.log`, 1er `HTTP 429` | aucune limite constatée sur 5 jours : 468 appels `transactions` du 2026-12-01 au 2026-12-07 (467 × 200, 1 × 422) : 223 le 2026-12-01 (dont 219 entre 17h et 18h), 33 le 2026-12-02 (2 sessions), 38 le 2026-12-03 (dont 30 entre 11h et 12h), 132 le 2026-12-04 (nouvelle session, dont 102 entre 15h et 16h), 32 le 2026-12-07 (entre 16h et 17h, 31 ancienne session + 1 nouvelle) ; 0 `HTTP 429` | ✅ | viser quand même ~4 synchros/j et gérer le 429 |

Légende du verdict : ✅ conforme · ⚠️ partiel ou contraignant · ❌ bloquant · ⬜ pas encore testé

## Glossaire des codes

Codes de la norme ISO 20022, repris par la DSP2 et l'API Enable Banking.

| Champ | Code | Signification | Vu dans le spike |
|-------|------|---------------|------------------|
| `status` | `BOOK` (*booked*) | opération comptabilisée, définitive, avec une `entry_reference` stable | oui |
| `status` | `PDNG` (*pending*) | opération en attente (ex. paiement par carte pas encore débité), sans référence ; libellé ou montant peuvent changer quand elle devient `BOOK` | oui |
| `status` | `OTHR` (*other*) | autre statut ; ici une opération programmée, datée dans le futur, sans référence | oui |
| `status` | `INFO` · `SCHD` · `HOLD` · `CNCL` · `RJCT` | information seule (sans impact sur le solde) · programmé · montant bloqué · annulé · rejeté | non |
| `credit_debit_indicator` | `CRDT` (*credit*) | argent qui entre | oui |
| `credit_debit_indicator` | `DBIT` (*debit*) | argent qui sort | oui |
| `balance_type` | `XPCD` (*expected*) | solde prévisionnel, opérations en attente comprises | oui (seul fourni) |
| `balance_type` | `CLBD` · `ITBD` · `ITAV` · `OPBD` | solde comptable en fin de journée · comptable en cours de journée · disponible en cours de journée · d'ouverture | non |
| `cash_account_type` | `CACC` (*current account*) | compte courant | oui (seul accessible) |
| `cash_account_type` | `SVGS` (*savings*) | compte d'épargne (livret) | non |
| `cash_account_type` | `CARD` | compte de carte | non |
| `usage` | `PRIV` / `ORGA` | compte de particulier / d'entreprise | `PRIV` |
| méthode d'authentification | `REDIRECT` | consentement validé sur le site de la banque, qui renvoie vers l'URL de redirection | oui |

## Détail par point

### 1. Types de comptes
| Compte | `cash_account_type` | `product` | Soldes OK (`balances`) | Transactions OK |
|--------|---------------------|-----------|------------------------|-----------------|
| Compte courant | `CACC` | non fourni (`product` vide) | oui : 1 seul solde, `XPCD`, sans `reference_date` ni `last_change_date_time` (2026-12-01) | |
| Livret | absent de la session | | | |

Remarques :
- Un seul compte dans la session : le compte courant. Le livret n'apparaît pas. La DSP2 ne couvre que les comptes de paiement, et un livret n'en est pas un.
- Confirmé le 2026-12-02 : lors du 2e consentement, La Banque Postale n'a proposé aucune liste de comptes à cocher, et la session ne contient toujours que le compte courant. Le livret est donc exclu côté banque, pas par un oubli lors de la liaison : définitivement hors périmètre de l'API.
- L'`uid` du compte est propre à une session. Pour retrouver le même compte après un renouvellement du consentement, l'application devra s'appuyer sur `identification_hash` (champ présent ici ; 4 valeurs dans `identification_hashes`).
- Test du nouveau consentement (2e `auth` + `session` le 2026-12-02 à 10:28, `valid_until` 2027-05-31T09:22:25Z) :
  - toujours 1 seul compte (`CACC`), et aucune liste de comptes proposée par la banque pendant l'authentification ;
  - `uid` différent (session 1 → session 2) : l'`uid` ne peut pas servir de clé en base ;
  - `identification_hash` identique, et les 4 `identification_hashes` communs aux deux sessions ; même IBAN : **`identification_hash` est la clé stable du compte** ;
  - l'ancienne session reste utilisable après la création de la nouvelle (appel `transactions` J-7 avec l'ancien `uid` : HTTP 200, 15 transactions) : les deux consentements coexistent, un renouvellement ne coupe pas l'accès en cours ;
  - mêmes transactions par les deux sessions (appels J-90 à 10:33, ancien puis nouvel `uid`, 129 transactions chacun) : 128/128 `entry_reference` communes au contenu identique, même ordre, `OTHR` sans référence identique : **les `entry_reference` survivent au renouvellement**, aucun doublon à craindre en base.

### 2. Profondeur d'historique
| Appel | `date_from` | Pages | Transactions | Plus ancienne | Plus récente |
|-------|-------------|-------|--------------|---------------|--------------|
| Défaut | (aucune) | 1 | 128 (127 `BOOK`, 1 `PDNG`) | 2026-09-02 | 2026-12-01 |
| J-90 | 2026-09-02 | 1 | 128 (identique au défaut) | 2026-09-02 | 2026-12-01 |
| J-90 (2e fois, 16:45) | 2026-09-02 | 1 | 128 (127 `BOOK`, 1 `PDNG`, 12 `CRDT`, 116 `DBIT`), mêmes champs renseignés | 2026-09-02 | 2026-12-01 |
| Long | 2020-01-01 | refusé : HTTP 422 `WRONG_TRANSACTIONS_PERIOD`, « You can not request transactions more than 90 days in the past » | | | |
| Livret | (aucune) | | | | |

Remarques : 128 transactions sur 90 jours tiennent en une seule page : la pagination (`continuation_key`) n'a pas encore été testée. La limite de 90 jours s'applique même juste après le consentement (refus 12 min après la création de la session), alors que le consentement annonce `transactions_extended_history: true`. Question ouverte : La Banque Postale ignore-t-elle cette option, ou faut-il la demander autrement (paramètre `strategy` à vérifier dans la doc) ? L'historique antérieur au premier branchement est définitivement inaccessible par l'API ; un import CSV ponctuel depuis l'espace client La Banque Postale serait la seule option pour l'amorcer.

### 3. Durée du consentement
- Maximum annoncé par la banque (`aspsps`) : 180 jours (15552000 s)
- Demandé dans `auth` (2026-12-01 vers 15:34, heure de Paris) : 180 jours moins 60 s → `valid_until` 2027-05-30T14:33:59Z
- Accordé (`valid_until` de `session`, créée le 2026-12-01 à 15:44) : 2027-05-30T14:33:59Z → 180 jours, identique à la demande
- Conséquence : renouvellement manuel tous les 180 jours (prochain avant le 2027-05-30), rappel à prévoir environ 14 jours avant (le 2027-05-16).
- Le consentement couvre `balances`, `transactions` et `transactions_extended_history` (tous à `true`) ; `accounts` vaut `null`.

### 4. Libellés et code commerçant
| Champ | Présent (n / total) | Remarques sur la qualité (sans recopier de libellé réel) |
|-------|---------------------|-----------------------------------------------------------|
| `remittance_information[]` | 128/128 | 2 à 4 lignes à concaténer ; 37 à 116 caractères (médiane 64) ; type d'opération en 1er mot pour 127/128 ; date incrustée dans 97/128 |
| `merchant_category_code` | 0/128 | absent |
| `creditor.name` | 0/128 | absent |
| `debtor.name` | 0/128 | absent |
| `bank_transaction_code.*` | 0/128 | absent |
| `entry_reference` (identifiant stable ?) | 127/128 | absent sur les `PDNG` et `OTHR` ; unique dans un appel ; stable entre 2 appels à 2 min d'écart (127/127, contenu identique) ; stable d'un jour à l'autre (125/125 communes, contenu identique, entre le 2026-12-01 17:22 et le 2026-12-02 09:23) ; pas de lien possible entre un `PDNG` et sa version `BOOK` (voir ci-dessous) |

Remarques (script anonymisé `stats_libelles.py`, 128 transactions sur 90 jours) :
- Type d'opération lisible dans les 2 premiers mots : `ACHAT CB` 90, `PRELEVEMENT DE` 16, `VIREMENT DE` 12, `VIREMENT POUR` 5, `VIREMENT INSTANTANE` 1, `FRAIS` 1, `CARTE` 1, `COTISATION` 1, autre 1. Il remplace le `bank_transaction_code` absent.
- `PRELEVEMENT DE …` et `VIREMENT DE/POUR …` contiennent probablement le nom de la contrepartie : compense en partie l'absence de `creditor.name` / `debtor.name` (à confirmer visuellement par le développeur).
- Date incrustée dans 97/128 libellés : permet sans doute de retrouver la date d'achat CB, absente des champs structurés.
- Majuscules : 109/128 ; longue référence (≥ 8 chiffres) : 36/128 ; n° de carte masqué : 1/128.
- `entry_reference` : toujours 12 caractères alphanumériques mixtes (127/128), absent sur l'unique `PDNG`.

Stabilité d'un jour à l'autre (`compare_transactions.py` puis `compare_non_appariees.py`, appel A du 2026-12-01 17:22 vs appel B du 2026-12-02 09:23, 129 transactions chacun) :
- 125 `entry_reference` communes, toutes au contenu identique ; aucune en double.
- 2 seulement dans A : débits du 2026-09-02, sortis de la fenêtre de 90 jours (B commence au 2026-09-03). Pas de référence perdue.
- `OTHR` du 2026-12-10 : présent dans A et B, contenu identique, toujours sans référence.
- `PDNG` du 2026-12-01 : disparu dans B, sans aucune transaction de même sens, montant et libellé. Il est sans doute devenu l'un des `BOOK` du 2026-12-01, avec un libellé ou un montant modifié : impossible de relier une opération en attente à sa version comptabilisée.
- 3 nouveaux `BOOK` dans B, tous datés du 2026-12-01 (débits), absents de l'appel du 2026-12-01 à 17:22 : des opérations apparaissent avec une `booking_date` passée.
- Récurrence : 39 libellés distincts une fois les chiffres retirés ; 19 reviennent au moins 2 fois (108 transactions) ; 8 apparaissent sur au moins 3 mois différents (66 transactions), candidats abonnements ou charges fixes.

### 5. IBAN de la contrepartie
| Champ | Présent (n / total) | Sur quels types d'opérations |
|-------|---------------------|------------------------------|
| `creditor_account.iban` | 0/128 | aucun type d'opération |
| `debtor_account.iban` | 0/128 | aucun type d'opération |

### 6. Synchronisations par jour
| Date | Heure | Commande | Statut HTTP |
|------|-------|----------|-------------|
| 2026-12-01 | 15:54 | `transactions` compte courant, sans date | 200 |
| 2026-12-01 | 15:56 | `transactions` compte courant, `date_from=2020-01-01` | 422 |
| 2026-12-01 | 15:56 | `transactions` compte courant, `date_from=2026-09-02` | 200 |
| 2026-12-01 | 16:45 | `transactions` compte courant, `date_from=2026-09-02` | 200 |
| 2026-12-01 | 17:00–17:59 | `transactions` compte courant, 219 appels | 200 (219/219) |
| 2026-12-02 | 09h | `transactions` compte courant (ancienne session), 30 appels | 200 (30/30) |
| 2026-12-02 | 10h | `transactions` compte courant, 2 appels ancienne session + 1 nouvelle session | 200 (3/3) |
| 2026-12-03 | 11h–12h | `transactions` compte courant (ancienne session), 38 appels dans la journée dont 30 sur ce créneau | 200 (38/38) |
| 2026-12-04 | 14h | `transactions` compte courant (nouvelle session), `date_from` = J-7, 30 appels | 200 (30/30) |
| 2026-12-04 | 15h–16h | `transactions` compte courant (nouvelle session), `date_from` = J-7, 102 appels | 200 (102/102) |
| 2026-12-07 | 16h | `transactions` compte courant, `date_from` = J-7, 31 appels ancienne session + 1 nouvelle session | 200 (32/32) |

Comptage : `grep '/transactions' spike-output/calls.log | awk '{print substr($1,1,10), $NF}' | sort | uniq -c`
Par heure : `grep '/transactions' spike-output/calls.log | awk '{print substr($1,12,2)"h", $NF}' | sort | uniq -c`
Plus simple : `spike quota [AAAA-MM-JJ]` (par jour, type d'appel, compte et statut ; détail par heure ; 1er `429`).

Relevé `spike quota` du 2026-12-01 (fin de journée) :

| Type d'appel | Compte | Statuts |
|--------------|--------|---------|
| `transactions` | compte courant | 200 × 222, 422 × 1 (`date_from` trop ancienne) |
| `balances` | compte courant | 200 × 3 |
| `balances` | `uid` erroné (commençant par `=`) | 422 × 6 : erreur de saisie de la variable, sans lien avec le quota |
| `application`, `aspsps`, `auth`, `sessions` | — | 200 × 1, 2, 1, 1 |

- Limite constatée : aucune le 2026-12-01 (1er jour du consentement) : 222 appels `transactions` `200` + 1 `422`, aucun `429` (total définitif). Aucune non plus le 2026-12-02 (2e jour, relevé `spike quota` à 10h) : 33 appels `transactions` `200` (32 ancienne session, 1 nouvelle), 3 `balances` `200`, aucun `429`. Un `POST /sessions` en `422` à 9h (code de retour sans doute déjà utilisé ou expiré), sans lien avec le quota. Les appels sont faits sans en-tête `PSU-IP-Address`, donc traités comme des synchros de fond : la limite DSP2 d'environ 4 accès/jour n'est pas appliquée par La Banque Postale ou par le connecteur (`beta`). Aucune non plus le 2026-12-03 (3e jour, relevé `spike quota` à 11h) : 38 appels `transactions` `200` sur l'ancienne session, dont 30 entre 11h et 12h, aucun `429`. L'ancienne session reste utilisable après la création de la nouvelle le 2026-12-02. Aucune non plus le 2026-12-04 (4e jour, relevé `spike quota` à 15h) : 132 appels `transactions` `200` sur la nouvelle session (`date_from` = J-7), dont 102 entre 15h et 16h, aucun `429`. Aucune non plus le 2026-12-07 (5e jour de mesure, relevé `spike quota` à 16h) : 32 appels `transactions` `200` (31 ancienne session, 1 nouvelle), aucun `429` ; s'y ajoutent, hors `calls.log`, les tests manuels du ticket #6 (script `curl`, 9 appels `transactions` sur les deux sessions, aucun `429`). Les deux sessions (2026-12-01 et 2026-12-02) restent utilisables 6 jours après.
- Réserves : mesure sur 5 jours (2026-12-01 au 2026-12-04, puis 2026-12-07), au début du consentement (période parfois plus souple) ; la banque peut appliquer la limite plus tard sans prévenir. L'application gère donc quand même le `429` (attendre la synchro suivante) et alerte si aucune synchro n'a réussi depuis 24 h.
- Quota séparé pour `balances` : non testé (aucun blocage atteint).
- Heure de remise à zéro du quota : sans objet tant qu'aucune limite n'est observée.

## Risques relevés
- Le connecteur La Banque Postale est marqué `beta` chez Enable Banking : des changements ou des pannes côté connecteur sont possibles. L'application devra gérer les échecs de synchronisation proprement (nouvelle tentative, alerte, pas de perte de données).
- Solde du compte courant : un seul solde, de type `XPCD` (solde prévisionnel, opérations en attente incluses), et **sans date**. Pas de solde comptabilisé (`CLBD` / `ITBD`). L'application devra horodater elle-même le solde avec l'heure de la synchro, et ne pourra pas rapprocher exactement solde et transactions comptabilisées.

- Transactions : seule la `booking_date` est fournie (pas de `value_date` ni de `transaction_date`). Les opérations en attente (`PDNG`) n'ont pas d'`entry_reference` : il faudra les remplacer à chaque synchro plutôt que les dédoublonner par identifiant.
- Opérations futures : l'appel du 2026-12-01 à 17:22 renvoie 129 transactions dont 1 au statut `OTHR`, débit, datée du 2026-12-10 (dans le futur) et sans `entry_reference`. Probablement une opération programmée (prélèvement annoncé, virement planifié ou débit différé). Traiter `OTHR` comme `PDNG` (remplacé à chaque synchro) ; utile pour prévoir les charges à venir.
- Passage `PDNG` → `BOOK` : le contenu change (libellé ou montant), et le `PDNG` n'a pas de référence. Il est impossible de les relier : supprimer toutes les `PDNG` et `OTHR` à chaque synchro et réinsérer celles de la réponse ; dédoublonner les `BOOK` par `entry_reference`.
- Comptabilisation tardive : des `BOOK` apparaissent le lendemain avec une `booking_date` de la veille. Une synchro ne doit pas repartir de la dernière date connue : redemander une fenêtre glissante (par exemple J-7) à chaque fois.
- Données très pauvres : ni code commerçant, ni nom ni IBAN de contrepartie, ni code d'opération. Toute la catégorisation et la détection d'abonnements reposeront sur le libellé, le montant et la date.

- Dédoublonnage : 3 transactions ont exactement le même contenu qu'une autre (date, montant, sens, libellé) dans un même appel, probablement des achats identiques le même jour. Le contenu ne peut donc pas servir de clé : la clé sera `entry_reference` (pour les `BOOK`). Les transactions ne sont pas triées par date dans la réponse ; l'ordre est cependant identique d'un appel à l'autre.

## Tests restants

Conditions du Go (à faire avant de clore la phase 0) :

| Test | Pourquoi | Comment | État |
|------|----------|---------|------|
| Quota sur plusieurs jours | confirmer l'absence de limite au-delà des 2 premiers jours | quelques appels `transactions` par jour pendant 2 ou 3 jours, puis `spike quota` | ✅ 3 jours sans `429` (2026-12-01 au 2026-12-03, 304 appels) |

Facultatifs (utiles pour la conception, sans effet sur le Go) :

| Test | Pourquoi | Comment | État |
|------|----------|---------|------|
| Nouveau consentement | savoir si l'`uid` change et si `identification_hash` reste stable, pour retrouver le compte en base à chaque renouvellement (sinon découvert seulement en mai 2027) | `spike auth`, `spike session <code>`, puis `spike accounts` pour comparer les deux sessions | ✅ fait le 2026-12-02 : `uid` différent, `identification_hash` identique (voir point 1) |
| Livret | vérifier s'il est exclu par la DSP2 ou simplement pas coché lors de la liaison | Control Panel Enable Banking, puis le choix des comptes pendant `auth` | ✅ fait le 2026-12-02 : aucune liste de comptes proposée par la banque, 1 seul compte `CACC` sur 2 consentements : livret exclu côté banque (voir point 1) |
| Passage `PDNG`/`OTHR` → `BOOK` (passé en facultatif le 2026-12-02) | observer d'autres cas ; sans effet sur la règle retenue (`PDNG`/`OTHR` remplacées à chaque synchro, `BOOK` dédoublonnées par `entry_reference`), qui n'a jamais besoin de relier un `PDNG` à son `BOOK` | vers le 2026-12-11 : appel J-90, puis `compare_non_appariees.py` avec l'export J-90 de la session 2 du 2026-12-02, pour voir ce que devient l'`OTHR` du 2026-12-10 | ⬜ à observer (1 cas `PDNG` vu) |
| Pagination | la `continuation_key` n'a jamais servi (tout tient en une page) | non testable avec ce compte ; l'application suivra la `continuation_key` si elle est présente | sans objet |

## Conclusion
- Go / No-go pour Enable Banking : **Go, avec conditions** (2026-12-02).
  - Aucun point bloquant pour les objectifs fonctionnels : les données suffisent pour catégoriser (libellé, montant, sens, date), suivre les budgets, émettre les alertes et détecter les abonnements.
  - Le seul ❌ (IBAN de contrepartie absent) ne bloque rien : virements et abonnements s'identifient par le libellé et la récurrence.
  - Les contraintes (compte courant seul, 90 jours d'historique, données pauvres, connecteur `beta`) se gèrent dans la conception, sans changer l'architecture cible.
  - Conditions : reconfirmer sur quelques jours l'absence de limite de synchro (fait : 5 jours sans `429`, 2026-12-07) ; accepter que les livrets restent hors périmètre (confirmé). Le comportement `PDNG` → `BOOK` n'est plus une condition (2026-12-02) : la règle de synchro retenue fonctionne quel que soit le résultat.
- Décisions pour la suite (fréquence de synchro, gestion du renouvellement du consentement, règles de catégorisation) :
  - **Synchro** : environ 4 par jour (toutes les 6 h), plus un bouton « actualiser » ; fenêtre glissante de 7 jours à chaque appel ; gestion du `HTTP 429` (attendre la synchro suivante, sans erreur bloquante) ; alerte si aucune synchro n'a réussi depuis 24 h.
  - **Stockage** : tout conserver en base dès le 1er jour, l'API ne rendant que 90 jours ; `BOOK` dédoublonnées par `entry_reference` ; `PDNG` et `OTHR` supprimées et réinsérées à chaque synchro ; solde `XPCD` horodaté avec l'heure de la synchro.
  - **Alertes** : déclenchées uniquement sur les `BOOK` (dépense inhabituelle, 80 % d'un budget), pour éviter une alerte en double quand un `PDNG` réapparaît en `BOOK` avec un autre libellé ; les `PDNG` comptent dans l'affichage des budgets à titre indicatif.
  - **Amorçage** (optionnel) : import CSV ponctuel depuis l'espace client La Banque Postale pour l'historique antérieur à 90 jours.
  - **Consentement** : renouvellement manuel tous les 180 jours ; stocker `valid_until` et envoyer un rappel par email et Web Push 14 jours avant (prochain : avant le 2027-05-30, rappel le 2027-05-16) ; retrouver le compte après renouvellement par `identification_hash` (vérifié : stable entre deux sessions, alors que l'`uid` change) ; renouveler avant l'expiration est possible sans coupure, l'ancienne session restant valide.
  - **Catégorisation** : moteur de règles sur le libellé normalisé, combinées au type d'opération, au sens et au montant ; création de règles depuis les corrections manuelles ; abonnements détectés par récurrence (voir « Catégorisation : approche retenue »).
  - **Adaptateur bancaire** : isoler dans l'adaptateur La Banque Postale la concaténation des lignes de libellé, l'extraction du type d'opération et la correspondance des statuts, pour garder le format interne indépendant de la banque.

### Catégorisation : approche retenue
Le libellé est la source principale, mais pas la seule : ni code commerçant, ni nom ou IBAN de contrepartie, ni code d'opération ne sont fournis (points 4 et 5).

| Donnée | Disponible | Utilité pour catégoriser |
|--------|------------|--------------------------|
| Libellé (`remittance_information[]`) | 128/128 | cœur du dispositif : commerçant ou contrepartie, type d'opération |
| Type d'opération (1ers mots du libellé) | 127/128 | `ACHAT CB`, `PRELEVEMENT DE`, `VIREMENT DE/POUR`, `FRAIS`, `COTISATION`… : remplace le `bank_transaction_code` absent |
| Sens (`CRDT` / `DBIT`) | 128/128 | sépare revenus et dépenses (ex. `VIREMENT DE` mensuel en crédit = salaire probable) |
| Montant | 128/128 | lève les ambiguïtés ; montant fixe = indice d'abonnement |
| Date et récurrence | 128/128 | détection des abonnements et charges fixes |
| Corrections manuelles | — | source la plus fiable à terme |

Démarche :
1. Normaliser le libellé : concaténer les lignes, retirer dates, chiffres et références (128 transactions → 39 libellés distincts sur 90 j).
2. Règles par mots-clés sur le libellé normalisé, combinables avec le type d'opération, le sens et une plage de montant.
3. Apprendre des corrections : une recatégorisation manuelle propose de créer une règle sur le libellé normalisé. Quelques dizaines de règles devraient couvrir l'essentiel.
4. Abonnements et charges fixes : détection par récurrence (libellé normalisé + montant proche + intervalle régulier), indépendante de la catégorie ; 8 candidats sur 3 mois différents dans le spike.

Limite : les paiements via un intermédiaire (plateforme de paiement, terminal mutualisé) affichent l'intermédiaire et non le vrai commerçant ; ils devront souvent être corrigés à la main. Un code commerçant ne l'aurait pas résolu non plus.

Conséquence : un moteur de règles sur libellé avec correction manuelle, conforme à l'architecture cible ; pas besoin d'apprentissage automatique.

## Annexe : commandes de vérification

Outil du spike : `EnableBankingSpike`, dans le dossier du spike (`spike-test/`, hors de ce dépôt), JDK 24, sans dépendance.
Il lit sa propre configuration `enable-banking.properties` (préfixe `enablebanking.`, ignorée par git) et écrit
dans `spike-output/`, qui contient de **vraies données bancaires** : ne pas l'ouvrir ni le commiter.

Depuis le dossier du spike :

```bash
S=src/main/java/com/barry/spike/enablebanking/EnableBankingSpike.java
# ou : mvn -q compile exec:java -Dexec.args="<commande> [arguments]"
```

### Consentement et session

```bash
java $S app                  # vérifie l'application (appel signé : valide l'id et la clé)
java $S aspsps               # banque configurée : durée max du consentement, méthodes d'auth
java $S auth                 # ouvre le consentement ; copier le paramètre code= de l'URL localhost (erreur normale)
java $S session <code>       # crée la session et donne l'uid du compte
```

### Reconfirmer l'absence de limite de synchro (point 6), un jour de plus

À refaire chaque jour de mesure, sur la session en cours (consentement encore valide) :

```bash
java $S accounts                                  # uid du compte courant et fin du consentement (aucun appel API)
ACC=<uid>                                         # pas UID : variable réservée de bash
FROM=$(date -d '7 days ago' +%F)                  # fenêtre glissante J-7, comme l'application

java $S transactions $ACC $FROM                   # 1 synchro ; à répéter ~4 fois dans la journée (toutes les 6 h)
for i in $(seq 1 30); do                          # ou une rafale, pour chercher la limite plus vite
  java $S transactions $ACC $FROM > /dev/null
done
java $S balances $ACC                             # solde XPCD (quota séparé non testé)

java $S quota $(date +%F)                         # bilan du jour : appels par type et statut, 1er HTTP 429 éventuel
```

Puis consigner le résultat dans le point 6 : une ligne dans le tableau des appels, le relevé `quota` du jour,
et la mise à jour de « Limite constatée » et de la ligne 6 de la synthèse. Un seul `HTTP 429` suffit à
établir une limite : noter alors l'heure du 1er `429` et, le lendemain, l'heure de remise à zéro.

### Comparer deux appels

Scripts du dossier `tools/`, qui ne produisent que des comptages anonymisés (jamais de libellé, montant ni référence) :

```bash
python3 -I tools/compare_transactions.py <fichier A> <fichier B>    # stabilité des entry_reference
python3 -I tools/compare_non_appariees.py <fichier A> <fichier B>   # PDNG devenues BOOK, comptabilisations tardives
python3 -I tools/stats_libelles.py <fichier>                        # structure et récurrence des libellés
```

Les fichiers comparés sont les exports `spike-output/transactions-<…>.json`.
