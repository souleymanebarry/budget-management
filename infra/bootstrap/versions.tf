terraform {
  # 1.15+: the S3 backend resolves credentials from `aws login`.
  required_version = ">= 1.15"

  required_providers {
    aws = {
      source = "hashicorp/aws"
      # 6.23+: provider resolves credentials from `aws login`.
      version = "~> 6.23"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.7"
    }
  }
}
