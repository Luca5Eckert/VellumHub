# AWS staging infrastructure

This configuration plans one amd64 EC2 instance in a dedicated VPC, with a public subnet, an Elastic IP, an encrypted gp3 root volume and a separate protected gp3 data volume and a pinned K3s installation. The node uses Session Manager for administration. The Security Group admits only TCP 80 and 443 from the CIDR supplied by the operator. The subnet and VPC use a different address range from the default K3s pod and service networks.

## Review a plan

Use Terraform 1.11 or compatible and authenticate the AWS CLI to the intended account. The rehearsal defaults are `us-east-1`, an amd64 `m7i.xlarge` (4 vCPUs and 16 GiB RAM), a 40 GiB gp3 system disk and a separate 80 GiB gp3 data volume. Check current pricing and capacity before applying. EC2, EBS, public IPv4, snapshots and outbound traffic can incur charges. For the first rehearsal, use your public IPv4 address as a `/32` CIDR.

Resolve the current Canonical Ubuntu 24.04 amd64 gp3 image in the target region. Confirm the active account before the lookup. The lookup is read-only.

```bash
aws sts get-caller-identity
aws ec2 describe-images --region us-east-1 --owners 099720109477 \
  --filters 'Name=name,Values=ubuntu/images/hvm-ssd-gp3/ubuntu-noble-24.04-amd64-server-*' \
            'Name=architecture,Values=x86_64' 'Name=state,Values=available' \
  --query 'sort_by(Images, &CreationDate)[-1].[ImageId,Name,CreationDate]' --output table
```

Record the reviewed image ID and source CIDR in a local `staging.tfvars` file. The explicit image ID keeps later plans from replacing the node merely because a new Ubuntu image was published.

```hcl
ami_id           = "<reviewed AMI ID>"
web_ingress_cidr = "<operator public IPv4 address>/32"
```

```bash
terraform init
terraform fmt -check -recursive
terraform validate
terraform test
terraform plan -var-file=staging.tfvars -out=staging.tfplan
terraform show staging.tfplan
```

The tests use a mocked AWS provider. The last two commands are for the selected AWS account. Review the plan, expected cost and permissions before applying it. This directory uses local state for an individual rehearsal. Keep state and plan files private. Configure an encrypted, access-controlled remote backend with state locking before sharing the environment with collaborators.

## Inspect the provisioned node

After applying the reviewed plan, run `bash verify-node.sh <region> "$(terraform output -raw instance_id)"`. It requires permission to inspect SSM instances, send the readiness command and read its status. Continue once the command confirms the data mount, K3s and Traefik. To inspect the node manually, use the Session Manager plugin and an operator IAM identity authorized for the instance.

```bash
aws ssm start-session --region <region> --target "$(terraform output -raw instance_id)"
```

Inside the session:

```bash
sudo cloud-init status --wait
sudo systemctl status k3s
sudo k3s kubectl get nodes
sudo k3s kubectl get pods -n kube-system
```

For remote Kubernetes administration, establish an SSM port forwarding session to port 6443 and use the node's kubeconfig with its loopback server address. Protect the kubeconfig as a cluster-admin credential.

Before deploying VellumHub, prepare an environment overlay with the actual HTTPS domains, issuer, callback, CORS, secrets and six verified image digests. The [Kind staging overlay](../../kubernetes/overlays/staging/README.md) demonstrates the application smoke test with test hosts and certificates. Repeat that test on the AWS environment using its actual endpoints.

This is a single-node rehearsal. The root volume is disposable. K3s and local-path volumes live on the separate EBS volume, which Terraform protects from destruction. Use an amd64 Nitro instance because bootstrap identifies the volume by its NVMe EBS ID. A bootstrap change that replaces the EC2 requires a maintenance window. Back up databases and application data, stop writes, stop K3s, flush and unmount the filesystem, then review the replacement plan. Create an EBS snapshot and practice restoring it onto a separate node before keeping durable data. EBS is AZ-bound and this workflow does not provide node failover.

## Render the application manifests

From the repository root, substitute the real DNS hosts and the frontend's registered OAuth callback:

```bash
python3 deploy/kubernetes/scripts/render-aws-staging.py \
  --auth-host auth-staging.your-domain.com --api-host api-staging.your-domain.com \
  --callback https://web.your-domain.com/oauth/callback > aws-staging.yaml
```

Create DNS records for the Auth and API hosts pointing to the environment's Elastic IP. Provide a TLS certificate covering both names in the `vellumhub-aws-tls` Secret. Provision the namespace, `vellumhub-secrets`, `vellumhub-jwt-private` and `vellumhub-jwt-public` using the same keys as the Kubernetes staging contract, with credentials from the environment's secret manager. For an Avro release also provision a separate `schema-registry-db` Secret with `username`, `password` and `url` (`jdbc:postgresql://registry-postgres:5432/registrydb`). Keep this disposable staging Registry internal and enforce NetworkPolicy. Point kubectl at the AWS K3s context and run `kubectl apply --dry-run=server -f aws-staging.yaml` before applying anything.

The render reuses the single-node staging stack and the existing image digests. Its eight stateful dependencies are local to the EC2 instance. This render adds default-deny policies and explicit paths for Traefik, DNS, JWKS and the internal application dependencies. It assumes the default K3s labels for CoreDNS and Traefik and uses the local plaintext Kafka broker. Validate the policies on the destination CNI before exposing traffic.

The AWS OAuth client ID defaults to `vellumhub-aws-staging`. Keep it stable for the same callback. To change an already registered callback, render with a new `--client-id`, coordinate the Auth and frontend cutover, and validate PKCE and logout. Keep the previous manifests and client settings for rollback. Retire the old registration through the authorized Auth maintenance process after confirming the new client, without deleting existing token/session rows as part of deployment.

## Deploy a validated release by tag

After the infrastructure is ready, enable `github_oidc_enabled` in the reviewed Terraform plan. This requires the account's GitHub Actions OIDC provider for `token.actions.githubusercontent.com` with audience `sts.amazonaws.com`. Terraform creates a role trusted only by this repository's `aws-staging` GitHub Environment and scopes SSM command execution to the staging instance. Set required reviewers on that environment and restrict deployment to protected `aws-v*` tags. Use a repository ruleset to restrict who can create or change those tags. The workflow checks that the Environment has reviewers and an exclusive `aws-v*` tag policy before requesting AWS credentials. The role can invoke only `VellumHub-UpdateStagingImages` on the staging node. The account-owned document accepts six validated digests through environment variables on the node. It runs a fixed rollout command and the role cannot edit it. Use an SSM Agent version that supports `ENV_VAR` parameter interpolation (3.3.2746.0 or later). The tag ruleset is an account-owner configuration step.

Configure these **GitHub Environment variables** using approved values:

| Variable | Value |
| --- | --- |
| `AWS_ACCOUNT_ID` | 12-digit target account |
| `AWS_REGION` | The Terraform region |
| `AWS_INSTANCE_ID` | Terraform `instance_id` output |
| `AWS_DEPLOY_ROLE_ARN` | Terraform `github_deploy_role_arn` output |

An operator first applies the reviewed staging overlay with the real DNS names, certificate, OAuth settings and credentials. The namespace and all six application Deployments must already exist. The tag workflow promotes images only. DNS, TLS, database settings and manifests remain under the operator's configuration change process.

Once the workflow is on `main` and **Publish validated images** has succeeded for the chosen commit, push a protected tag such as `aws-v0.1.0` pointing to that exact commit. The workflow verifies the complete manifest, checks node readiness and validates all six image updates with server-side dry runs. It applies the digest updates and waits for each Deployment rollout. From an authorized client, verify public HTTPS, PKCE and the Kafka projection before treating the release as ready.

A failed rollout is reported with its SSM command ID. Review the command output in AWS and choose a known-good validated release before retrying. Check Flyway compatibility and backup recovery before rolling applications back across schema changes.

## Move state to a shared S3 backend

Before running Terraform from multiple machines, provision a separate private S3 bucket with versioning, public access blocked and access restricted to the infrastructure operators. Use `backend.tf.example` as the local `backend.tf` and select an environment-specific state key. Back up existing local state and run `terraform init -migrate-state` with the bucket, key and region supplied using `-backend-config`. Confirm the migrated state and locking before making changes. The bucket is bootstrapped separately from the stack whose state it stores.
