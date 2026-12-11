# Réponses Enable Banking inventées

Réponses de l'API Enable Banking (La Banque Postale) pour le scénario de bout en bout du #19 : trois synchros
successives d'un même compte. **Toutes les données sont inventées** : aucun libellé, montant, référence ni
identifiant réel. Le format suit l'API (champs à `null` là où La Banque Postale n'envoie rien, d'après le spike).

| Synchro | Heure (UTC) | `date_from` | Fichiers |
|---|---|---|---|
| Jour 1 | 2030-03-18 06:00 | 2030-03-11 | `day-1-transactions-page-1.json` (avec `continuation_key`), `day-1-transactions-page-2.json`, `day-1-balances.json` |
| Jour 2 | 2030-03-19 06:00 | 2030-03-12 | `day-2-transactions.json`, `day-2-balances.json` |
| Jour 3 | 2030-03-20 06:00 | 2030-03-13 | `day-3-transactions.json`, `day-3-balances.json` |

Transactions et pièges reproduits :

| Réf. | Statut | Date | Montant | Libellé | Jours | Piège |
|---|---|---|---|---|---|---|
| `FKREF0000001` | `BOOK` | 03-12 | -34,90 | ACHAT CB FAKE MARKET | 1, 2 | sort de la fenêtre au jour 3, doit rester en base |
| `FKREF0000002` | `BOOK` | 03-13 | -4,50 | ACHAT CB FAKE BAKERY | 1, 2, 3 | doublon légitime de `…003` |
| `FKREF0000003` | `BOOK` | 03-13 | -4,50 | ACHAT CB FAKE BAKERY | 1, 2, 3 | doublon légitime de `…002` |
| `FKREF0000004` | `BOOK` | 03-14 | -650,00 | PRELEVEMENT DE FAKE LANDLORD | 1, 2, 3 | page 2 au jour 1 |
| `FKREF0000005` | `BOOK` | 03-15 | +1 800,00 | VIREMENT DE FAKE EMPLOYER | 1, 2, 3 | crédit |
| aucune | `PDNG` | 03-17 | -27,80 | ACHAT CB FAKE MARKET | 1 | devient `…006` au jour 2 |
| aucune | `OTHR` | 03-25 | -300,00 | VIREMENT POUR FAKE SAVINGS | 1, 2, 3 | opération programmée, datée dans le futur |
| `FKREF0000006` | `BOOK` | 03-17 | -27,80 | ACHAT CB FAKE MARKET … FAKE MARKET CITY | 2, 3 | ancienne `PDNG`, libellé allongé, sans lien avec elle |
| `FKREF0000007` | `BOOK` | 03-17 | -12,00 | ACHAT CB FAKE KIOSK | 2, 3 | comptabilisation tardive : datée de la veille de la synchro du jour 1 |
| aucune | `PDNG` | 03-18 | -9,99 | ACHAT CB FAKE STREAMING | 2, 3 | nouvelle `PDNG` |

Les règles du jeu `scripts/data-it.sql` catégorisent `FAKE MARKET` (Courses), `FAKE LANDLORD` (Logement) et
`FAKE EMPLOYER` en crédit (Revenus) ; les autres restent sans catégorie.
