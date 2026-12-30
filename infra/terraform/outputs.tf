output "api_hostname" {
  description = "Point your API domain at this name."
  value       = aws_lb.main.dns_name
}

output "image_bucket" {
  value = aws_s3_bucket.images.id
}
