# State stored in the bucket created by infra/bootstrap.
# Backend blocks cannot use variables: values are repeated here on purpose.
terraform {
  backend "s3" {
    bucket       = "budget-management-tfstate-08a06a57"
    key          = "prod/terraform.tfstate"
    region       = "eu-north-1"
    encrypt      = true
    use_lockfile = true
  }
}
