variable "region" {
  description = "AWS region imposed by the project account."
  type        = string
  default     = "eu-north-1"
}

variable "project" {
  description = "Project name, used in resource names and tags."
  type        = string
  default     = "budget-management"
}
