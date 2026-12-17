# Production stack: network, EC2 instance, DNS, emails, monitoring (added by later tickets).

provider "aws" {
  region = var.region

  default_tags {
    tags = {
      Project   = var.project
      ManagedBy = "terraform"
      Stack     = "prod"
    }
  }
}
