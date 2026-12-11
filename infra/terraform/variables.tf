variable "aws_account_id" {
  description = "Target AWS account ID (placeholder - set in terraform.tfvars)."
  type        = string
}

variable "aws_region" {
  description = "AWS region, e.g. eu-central-1."
  type        = string
}

variable "project" {
  type    = string
  default = "flagship"
}

variable "environment" {
  type    = string
  default = "dev"
}

variable "vpc_cidr" {
  type    = string
  default = "10.20.0.0/16"
}

variable "az_count" {
  description = "Number of availability zones (>= 2 for ALB and RDS subnet groups)."
  type        = number
  default     = 2
}

variable "db_instance_class" {
  type    = string
  default = "db.t4g.micro"
}

variable "db_username" {
  type    = string
  default = "flagship_admin"
}

variable "acm_certificate_arn" {
  description = "ACM certificate ARN for the HTTPS listener. Empty = HTTP only (demo)."
  type        = string
  default     = ""
}

variable "hosts" {
  description = "Host names routed by the ALB to each service (host-based routing)."
  type = object({
    orders_ui   = string
    orders_api  = string
    support_ui  = string
    support_api = string
  })
}

variable "image_tag" {
  description = "Container image tag deployed for all services (CI sets this to the git SHA)."
  type        = string
  default     = "latest"
}

variable "desired_count" {
  type    = number
  default = 1
}
