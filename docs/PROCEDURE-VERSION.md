# Procédure de version — budget-management

2026-12-14 · ticket #73

## Principes

- **SemVer** `MAJEUR.MINEUR.CORRECTIF`, en `0.x` tant que le MVP n'est pas en production.
- **Pas de `-SNAPSHOT`** : rien n'est publié dans un dépôt Maven. Le `pom.xml` porte la version en cours ;
  entre deux versions, les builds se distinguent par le SHA du commit.
- **Une version = un tag git annoté `vX.Y.Z` sur `main`**, posé après la fusion de la PR qui change la version.
  Pas de `maven-release-plugin`.
- **Version visible** : `GET /actuator/info` renvoie `build.version` et `git.commit` (identifiant, date).

## Jalons prévus

| Version | Moment |
| --- | --- |
| `0.1.0` | fin de la phase 1a (socle local) |
| `0.2.0` | fin de la phase 1b (première mise en ligne) |
| `1.0.0` | MVP complet (fin de la phase 2) |

Entre deux jalons : `MINEUR` pour une fonctionnalité livrée en production, `CORRECTIF` pour une correction seule.

## Publier une version

1. Dans la PR d'un ticket, changer la version, depuis `backend/` :
   ```bash
   ./mvnw versions:set -DnewVersion=X.Y.Z -DgenerateBackupPoms=false
   ```
   Commit : `chore(budget-mgmt-<n°>) 🔖: set version X.Y.Z`.
2. Fusionner la PR, puis mettre `main` à jour en local :
   ```bash
   git switch main && git pull --ff-only
   ```
3. Poser le tag sur le commit fusionné et le pousser :
   ```bash
   git tag -a vX.Y.Z -m "vX.Y.Z: <résumé>"
   git push origin vX.Y.Z
   ```
4. Vérifier : `git describe --tags` affiche `vX.Y.Z`, et `/actuator/info` de l'application relancée affiche `X.Y.Z`.

Les fusions se font en rebase : les SHA changent à la fusion. Le tag se pose donc **toujours sur `main` après la fusion**,
jamais sur la branche du ticket.

## Images Docker (#27)

Chaque image porte deux tags : le SHA du commit (toujours) et la version `X.Y.Z` (quand le commit est tagué).
