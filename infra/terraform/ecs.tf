resource "aws_ecs_cluster" "main" {
  name = local.name
  setting {
    name  = "containerInsights"
    value = "enabled"
  }
}

resource "aws_cloudwatch_log_group" "svc" {
  for_each          = local.services
  name              = "/ecs/${local.name}/${each.key}"
  retention_in_days = 14
}

# --- IAM ---
data "aws_iam_policy_document" "ecs_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

resource "aws_iam_role" "execution" {
  name               = "${local.name}-ecs-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_assume.json
}

resource "aws_iam_role_policy_attachment" "execution" {
  role       = aws_iam_role.execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

# Allow the execution role to read secrets injected into containers.
resource "aws_iam_role_policy" "execution_secrets" {
  name = "read-app-secrets"
  role = aws_iam_role.execution.id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect   = "Allow"
      Action   = ["secretsmanager:GetSecretValue"]
      Resource = concat([aws_db_instance.main.master_user_secret[0].secret_arn], [for s in aws_secretsmanager_secret.jwt : s.arn])
    }]
  })
}

# JWT key pairs per backend. Values are set out-of-band (never in Terraform state/code):
#   aws secretsmanager put-secret-value --secret-id <arn> --secret-string '{"private":"...","public":"..."}'
resource "aws_secretsmanager_secret" "jwt" {
  for_each = toset(["order-backend", "support-backend"])
  name     = "${local.name}/${each.key}/jwt"
}

locals {
  db_secret = aws_db_instance.main.master_user_secret[0].secret_arn
  backend_env = {
    order-backend = {
      SERVER_PORT          = "8081"
      DB_URL               = "jdbc:postgresql://${aws_db_instance.main.address}:5432/orders"
      CORS_ALLOWED_ORIGINS = "https://${var.hosts.orders_ui}"
      COOKIE_SECURE        = "true"
    }
    support-backend = {
      SERVER_PORT          = "8082"
      DB_URL               = "jdbc:postgresql://${aws_db_instance.main.address}:5432/support"
      CORS_ALLOWED_ORIGINS = "https://${var.hosts.support_ui}"
      COOKIE_SECURE        = "true"
    }
    order-frontend   = { API_URL = "https://${var.hosts.orders_api}" }
    support-frontend = { API_URL = "https://${var.hosts.support_api}" }
  }
  backend_secrets = {
    for svc in ["order-backend", "support-backend"] : svc => [
      { name = "DB_USERNAME", valueFrom = "${local.db_secret}:username::" },
      { name = "DB_PASSWORD", valueFrom = "${local.db_secret}:password::" },
      { name = "JWT_PRIVATE_KEY", valueFrom = "${aws_secretsmanager_secret.jwt[svc].arn}:private::" },
      { name = "JWT_PUBLIC_KEY", valueFrom = "${aws_secretsmanager_secret.jwt[svc].arn}:public::" },
    ]
  }
}

resource "aws_ecs_task_definition" "svc" {
  for_each                 = local.services
  family                   = "${local.name}-${each.key}"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = endswith(each.key, "backend") ? 512 : 256
  memory                   = endswith(each.key, "backend") ? 1024 : 512
  execution_role_arn       = aws_iam_role.execution.arn

  container_definitions = jsonencode([{
    name         = each.key
    image        = "${aws_ecr_repository.svc[each.key].repository_url}:${var.image_tag}"
    essential    = true
    portMappings = [{ containerPort = each.value.port, protocol = "tcp" }]
    environment  = [for k, v in local.backend_env[each.key] : { name = k, value = v }]
    secrets      = lookup(local.backend_secrets, each.key, [])
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.svc[each.key].name
        awslogs-region        = var.aws_region
        awslogs-stream-prefix = each.key
      }
    }
  }])
}

resource "aws_ecs_service" "svc" {
  for_each        = local.services
  name            = each.key
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.svc[each.key].arn
  desired_count   = var.desired_count
  launch_type     = "FARGATE"

  network_configuration {
    subnets          = aws_subnet.private[*].id
    security_groups  = [aws_security_group.ecs.id]
    assign_public_ip = false
  }

  load_balancer {
    target_group_arn = aws_lb_target_group.svc[each.key].arn
    container_name   = each.key
    container_port   = each.value.port
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  depends_on = [aws_lb_listener_rule.svc]
}
