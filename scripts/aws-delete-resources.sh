#!/usr/bin/env bash
set -euo pipefail
REGION="eu-west-3"
ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
TICKETS_BUCKET="utopios-tickets-${ACCOUNT_ID}"
REPORTS_BUCKET="utopios-reports-${ACCOUNT_ID}"

for B in "$TICKETS_BUCKET" "$REPORTS_BUCKET"; do
  echo "Vidage + suppression $B"
  aws s3 rm "s3://$B" --recursive || true
  aws s3api delete-bucket --bucket "$B" --region "$REGION" || true
done

aws dynamodb delete-table --table-name utopios-events   --region "$REGION" || true
aws dynamodb delete-table --table-name utopios-bookings --region "$REGION" || true
echo "Nettoyage terminé."