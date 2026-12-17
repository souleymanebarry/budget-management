# Infra Terraform

Infrastructure AWS du projet, 100 % Terraform, région Stockholm (`eu-north-1`).

## Structure

| Dossier | Rôle | Clé d'état |
|---|---|---|
| `bootstrap/` | bucket S3 qui stocke tous les états Terraform (versionné, chiffré, `prevent_destroy`) | `bootstrap/terraform.tfstate` |
| `prod/` | environnement de production (EC2, DNS, SES, surveillance…), rempli par les tickets suivants | `prod/terraform.tfstate` |

États dans le bucket `budget-management-tfstate-08a06a57`, verrou natif S3 (`use_lockfile`), sans DynamoDB.

## Prérequis

- AWS CLI v2 et Terraform ≥ 1.15 (voir `docs/PROCEDURE-COMPTE-AWS.md`).
- Connexion sans clé d'accès IAM :

```bash
aws login --profile budget
export AWS_PROFILE=budget
```

## Utilisation

Depuis le dossier de la stack (`infra/prod/` en général) :

```bash
terraform init      # première fois, ou après un changement de provider/backend
terraform plan
terraform apply
terraform fmt -recursive   # avant de commiter
```

## Bootstrap (déjà fait, une seule fois)

1. `terraform apply` dans `bootstrap/` avec un état local (sans `backend.tf`).
2. Ajout de `backend.tf` puis `terraform init -migrate-state` : l'état part dans le bucket.
3. `terraform plan` sans changement, puis suppression des copies locales de l'état.

Le bucket ne doit jamais être supprimé : il contient l'état de toute l'infra.

## Règles

- `.terraform/`, `*.tfstate*` et `*.tfplan` sont ignorés par git ; `.terraform.lock.hcl` est commité.
- Pas de secret dans le code Terraform : les secrets vont dans SSM Parameter Store.
- CI (`.github/workflows/terraform-ci.yml`) : `fmt -check` et `validate` sur chaque stack, sans accès AWS.
  Le `plan` en CI viendra avec l'accès OIDC (#33).
