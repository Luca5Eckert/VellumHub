variable "github_oidc_enabled" {
  type        = bool
  default     = false
  description = "Create the staging workflow role when this AWS account already trusts the GitHub Actions OIDC provider."
}

data "aws_caller_identity" "current" {
  count = var.github_oidc_enabled ? 1 : 0
}

data "aws_partition" "current" {
  count = var.github_oidc_enabled ? 1 : 0
}

resource "aws_iam_role" "github_deploy" {
  count       = var.github_oidc_enabled ? 1 : 0
  name_prefix = "vellumhub-aws-staging-gh-"
  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = "sts:AssumeRoleWithWebIdentity"
      Principal = {
        Federated = "arn:${data.aws_partition.current[0].partition}:iam::${data.aws_caller_identity.current[0].account_id}:oidc-provider/token.actions.githubusercontent.com"
      }
      Condition = {
        StringEquals = {
          "token.actions.githubusercontent.com:aud" = "sts.amazonaws.com"
          "token.actions.githubusercontent.com:sub" = "repo:Luca5Eckert/VellumHub:environment:aws-staging"
        }
      }
    }]
  })
}

resource "aws_iam_role_policy" "github_deploy" {
  count = var.github_oidc_enabled ? 1 : 0
  role  = aws_iam_role.github_deploy[0].id
  policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Effect = "Allow"
      Action = "ssm:SendCommand"
      Resource = [
        aws_instance.node.arn,
        "arn:${data.aws_partition.current[0].partition}:ssm:${var.aws_region}::document/AWS-RunShellScript"
      ]
      }, {
      Effect   = "Allow"
      Action   = ["ssm:DescribeInstanceInformation", "ssm:ListCommandInvocations"]
      Resource = "*"
      Condition = {
        StringEquals = { "aws:RequestedRegion" = var.aws_region }
      }
    }]
  })
}

output "github_deploy_role_arn" {
  description = "GitHub Environment role ARN when the OIDC integration is enabled."
  value       = try(aws_iam_role.github_deploy[0].arn, null)
}
