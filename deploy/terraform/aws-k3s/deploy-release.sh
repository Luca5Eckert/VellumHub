#!/usr/bin/env bash
set -euo pipefail
region="${1:?AWS region required}"
instance="${2:?Instance ID required}"
parameters="${3:?SSM parameters file required}"

ssm=(aws --region "$region" ssm)
command_id="$("${ssm[@]}" send-command --instance-ids "$instance" \
  --document-name VellumHub-UpdateStagingImages --parameters "file://$parameters" \
  --query 'Command.CommandId' --output text)"
echo "SSM deployment command $command_id"
for _ in $(seq 1 155); do
  status="$("${ssm[@]}" list-command-invocations --command-id "$command_id" \
    --instance-id "$instance" --query 'CommandInvocations[0].Status' --output text)"
  case "$status" in
    Success) echo "All VellumHub deployments rolled out"; exit 0 ;;
    Failed|Cancelled|TimedOut|Cancelling) echo "SSM deployment ended as $status" >&2; exit 1 ;;
  esac
  sleep 8
done
echo "SSM deployment did not finish within the polling deadline" >&2
exit 1
