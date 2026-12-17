# The bootstrap state lives in the bucket it creates (migrated after the first apply).
# Backend blocks cannot use variables: values are repeated here on purpose.
terraform {
  backend "s3" {
    bucket       = "budget-management-tfstate-08a06a57"
    key          = "bootstrap/terraform.tfstate"
    region       = "eu-north-1"
    encrypt      = true
    use_lockfile = true
  }
}
