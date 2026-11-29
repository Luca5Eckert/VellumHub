locals {
  deployment_services = ["auth", "gateway", "user", "catalog", "engagement", "recommendation"]
}

resource "aws_ssm_document" "deploy" {
  count           = var.github_oidc_enabled ? 1 : 0
  name            = "VellumHub-UpdateStagingImages"
  document_type   = "Command"
  document_format = "JSON"
  content = jsonencode({
    schemaVersion = "2.2"
    description   = "Update only the six existing VellumHub staging deployments."
    parameters = {
      for service in local.deployment_services : "${service}Digest" => {
        type              = "String"
        allowedPattern    = "^sha256:[a-f0-9]{64}$"
        interpolationType = "ENV_VAR"
      }
    }
    mainSteps = [{
      action = "aws:runShellScript"
      name   = "updateImages"
      inputs = {
        timeoutSeconds = "1200"
        runCommand     = [file("${path.module}/update-images-on-node.sh")]
      }
    }]
  })
}

output "github_deploy_document_name" {
  description = "Restricted SSM document used by the GitHub staging workflow."
  value       = try(aws_ssm_document.deploy[0].name, null)
}
