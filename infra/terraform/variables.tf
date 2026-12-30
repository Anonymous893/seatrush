variable "name" {
  description = "Prefix for every resource."
  type        = string
  default     = "seatrush"
}

variable "region" {
  type    = string
  default = "us-east-1"
}

variable "image_registry" {
  description = "Where CI pushes the service images, for example ghcr.io/you/seatrush."
  type        = string
}

variable "image_tag" {
  description = "Image tag to run. CI tags every image with the commit SHA."
  type        = string
  default     = "latest"
}

variable "certificate_arn" {
  description = "ACM certificate for the load balancer."
  type        = string
}

variable "web_base_url" {
  description = "Public address of the frontend, for example https://seatrush.example.com."
  type        = string
}

variable "oidc_issuer" {
  description = "Keycloak realm URL, or any OpenID Connect issuer that puts roles in realm_access.roles."
  type        = string
}

variable "stripe_secret_key" {
  type      = string
  sensitive = true
}

variable "stripe_webhook_secret" {
  type      = string
  sensitive = true
}

variable "smtp_host" {
  type    = string
  default = "email-smtp.us-east-1.amazonaws.com"
}

variable "smtp_user" {
  type      = string
  sensitive = true
}

variable "smtp_password" {
  type      = string
  sensitive = true
}

variable "mail_from" {
  description = "Sender address. It must be verified with your mail provider."
  type        = string
}
