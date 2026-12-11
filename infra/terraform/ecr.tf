locals {
  services = {
    order-backend    = { port = 8081, health = "/actuator/health/readiness", host = var.hosts.orders_api }
    order-frontend   = { port = 80, health = "/", host = var.hosts.orders_ui }
    support-backend  = { port = 8082, health = "/actuator/health/readiness", host = var.hosts.support_api }
    support-frontend = { port = 80, health = "/", host = var.hosts.support_ui }
  }
}

resource "aws_ecr_repository" "svc" {
  for_each             = local.services
  name                 = "${var.project}/${each.key}"
  image_tag_mutability = "IMMUTABLE"
  image_scanning_configuration {
    scan_on_push = true
  }
}

resource "aws_ecr_lifecycle_policy" "svc" {
  for_each   = aws_ecr_repository.svc
  repository = each.value.name
  policy = jsonencode({
    rules = [{
      rulePriority = 1
      description  = "Keep last 20 images"
      selection    = { tagStatus = "any", countType = "imageCountMoreThan", countNumber = 20 }
      action       = { type = "expire" }
    }]
  })
}
