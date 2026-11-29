output "public_ip" {
  value = aws_eip.cravedash.public_ip
}

output "gateway_url" {
  description = "Deployment URL of the API gateway"
  value       = "http://${aws_eip.cravedash.public_ip}:8000"
}

output "eureka_dashboard_url" {
  value = "http://${aws_eip.cravedash.public_ip}:9000"
}

output "ssh_command" {
  value = var.key_name == "" ? "SSH disabled (no key_name set)" : "ssh -i ${var.key_name}.pem ubuntu@${aws_eip.cravedash.public_ip}"
}
