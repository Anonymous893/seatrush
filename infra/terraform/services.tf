locals {
  kafka = aws_msk_cluster.main.bootstrap_brokers

  shared_environment = {
    REDIS_HOST              = aws_elasticache_replication_group.main.primary_endpoint_address
    KAFKA_BOOTSTRAP_SERVERS = local.kafka
    OIDC_ISSUER             = var.oidc_issuer
    OIDC_JWKS               = "${var.oidc_issuer}/protocol/openid-connect/certs"
    WEB_BASE_URL            = var.web_base_url
    AWS_REGION              = var.region
  }

  services = {
    gateway = {
      port = 8080, cpu = 512, memory = 1024, min = 2, max = 6, database = null, secrets = []
      environment = {
        EVENT_SERVICE_URL   = "http://event-service:8081"
        BOOKING_SERVICE_URL = "http://booking-service:8082"
        PAYMENT_SERVICE_URL = "http://payment-service:8083"
      }
    }
    event-service = {
      port        = 8081, cpu = 256, memory = 1024, min = 1, max = 4, database = "events", secrets = []
      environment = { S3_BUCKET = aws_s3_bucket.images.id }
    }
    booking-service = {
      port        = 8082, cpu = 1024, memory = 2048, min = 2, max = 10, database = "bookings", secrets = []
      environment = {}
    }
    payment-service = {
      port        = 8083, cpu = 256, memory = 1024, min = 1, max = 4, database = "payments"
      secrets     = ["STRIPE_SECRET_KEY", "STRIPE_WEBHOOK_SECRET"]
      environment = { BOOKING_SERVICE_URL = "http://booking-service:8082" }
    }
    notification-service = {
      port        = 8084, cpu = 256, memory = 1024, min = 1, max = 2, database = "notifications"
      secrets     = ["SMTP_USER", "SMTP_PASSWORD"]
      environment = { SMTP_HOST = var.smtp_host, SMTP_PORT = "587", SMTP_AUTH = "true", MAIL_FROM = var.mail_from }
    }
  }
}

resource "aws_ecs_cluster" "main" {
  name = var.name

  setting {
    name  = "containerInsights"
    value = "enabled"
  }
}

resource "aws_service_discovery_http_namespace" "main" {
  name = var.name
}

resource "aws_cloudwatch_log_group" "service" {
  for_each          = local.services
  name              = "/${var.name}/${each.key}"
  retention_in_days = 14
}

data "aws_iam_policy_document" "assume_task" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}

# Used by ECS itself to pull images, write logs and read secrets.
resource "aws_iam_role" "execution" {
  name_prefix        = "${var.name}-execution-"
  assume_role_policy = data.aws_iam_policy_document.assume_task.json
}

resource "aws_iam_role_policy_attachment" "execution" {
  role       = aws_iam_role.execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

resource "aws_iam_role_policy" "read_secrets" {
  role = aws_iam_role.execution.id
  policy = jsonencode({
    Version   = "2012-10-17"
    Statement = [{ Effect = "Allow", Action = "secretsmanager:GetSecretValue", Resource = aws_secretsmanager_secret.app.arn }]
  })
}

# Used by the application code. Only event-service touches AWS, and only the image bucket.
resource "aws_iam_role" "event_service" {
  name_prefix        = "${var.name}-events-"
  assume_role_policy = data.aws_iam_policy_document.assume_task.json
}

resource "aws_iam_role_policy" "images" {
  role = aws_iam_role.event_service.id
  policy = jsonencode({
    Version   = "2012-10-17"
    Statement = [{ Effect = "Allow", Action = ["s3:GetObject", "s3:PutObject"], Resource = "${aws_s3_bucket.images.arn}/*" }]
  })
}

resource "aws_ecs_task_definition" "service" {
  for_each = local.services

  family                   = "${var.name}-${each.key}"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = each.value.cpu
  memory                   = each.value.memory
  execution_role_arn       = aws_iam_role.execution.arn
  task_role_arn            = each.key == "event-service" ? aws_iam_role.event_service.arn : null

  container_definitions = jsonencode([{
    name         = "app"
    image        = "${var.image_registry}/${each.key}:${var.image_tag}"
    portMappings = [{ name = "http", containerPort = each.value.port, appProtocol = "http" }]

    environment = [
      for name, value in merge(
        local.shared_environment,
        each.value.environment,
        each.value.database == null ? {} : {
          DB_HOST = aws_db_instance.service[each.value.database].address
          DB_USER = var.name
        }
      ) : { name = name, value = value }
    ]
    secrets = [
      for name in concat(each.value.database == null ? [] : ["DB_PASSWORD"], each.value.secrets) :
      { name = name, valueFrom = "${aws_secretsmanager_secret.app.arn}:${name}::" }
    ]

    healthCheck = {
      command     = ["CMD-SHELL", "wget -qO- http://localhost:${each.value.port}/actuator/health/liveness || exit 1"]
      startPeriod = 90
    }
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.service[each.key].name
        awslogs-region        = var.region
        awslogs-stream-prefix = "app"
      }
    }
  }])
}

resource "aws_ecs_service" "service" {
  for_each = local.services

  name            = each.key
  cluster         = aws_ecs_cluster.main.id
  task_definition = aws_ecs_task_definition.service[each.key].arn
  launch_type     = "FARGATE"
  desired_count   = each.value.min

  network_configuration {
    subnets         = aws_subnet.private[*].id
    security_groups = [aws_security_group.services.id]
  }

  service_connect_configuration {
    enabled   = true
    namespace = aws_service_discovery_http_namespace.main.arn

    service {
      port_name = "http"
      client_alias {
        dns_name = each.key
        port     = each.value.port
      }

      # Seat maps hold one WebSocket open for as long as someone is choosing seats.
      timeout {
        idle_timeout_seconds        = 3600
        per_request_timeout_seconds = 0
      }
    }
  }

  dynamic "load_balancer" {
    for_each = each.key == "gateway" ? [1] : []
    content {
      target_group_arn = aws_lb_target_group.gateway.arn
      container_name   = "app"
      container_port   = each.value.port
    }
  }

  deployment_circuit_breaker {
    enable   = true
    rollback = true
  }

  lifecycle {
    ignore_changes = [desired_count] # Owned by autoscaling.
  }

  depends_on = [aws_lb_listener.https]
}

resource "aws_appautoscaling_target" "service" {
  for_each = local.services

  service_namespace  = "ecs"
  resource_id        = "service/${aws_ecs_cluster.main.name}/${aws_ecs_service.service[each.key].name}"
  scalable_dimension = "ecs:service:DesiredCount"
  min_capacity       = each.value.min
  max_capacity       = each.value.max
}

resource "aws_appautoscaling_policy" "cpu" {
  for_each = local.services

  name               = "${each.key}-cpu"
  policy_type        = "TargetTrackingScaling"
  service_namespace  = aws_appautoscaling_target.service[each.key].service_namespace
  resource_id        = aws_appautoscaling_target.service[each.key].resource_id
  scalable_dimension = aws_appautoscaling_target.service[each.key].scalable_dimension

  target_tracking_scaling_policy_configuration {
    target_value = 60
    predefined_metric_specification {
      predefined_metric_type = "ECSServiceAverageCPUUtilization"
    }
  }
}
