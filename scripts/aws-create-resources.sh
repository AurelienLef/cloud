#!/usr/bin/env bash
set -euo pipefail

REGION="eu-west-3"
ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)
TICKETS_BUCKET="utopios-tickets-${ACCOUNT_ID}"
REPORTS_BUCKET="utopios-reports-${ACCOUNT_ID}"

echo "== Compte AWS : ${ACCOUNT_ID} / Region : ${REGION} =="

echo "== Tables DynamoDB =="
aws dynamodb create-table \
  --table-name utopios-events \
  --attribute-definitions AttributeName=id,AttributeType=S \
  --key-schema AttributeName=id,KeyType=HASH \
  --billing-mode PAY_PER_REQUEST \
  --region "$REGION" >/dev/null 2>&1 && echo "  events : cree" || echo "  events : existe deja"

aws dynamodb create-table \
  --table-name utopios-bookings \
  --attribute-definitions \
      AttributeName=id,AttributeType=S \
      AttributeName=customerName,AttributeType=S \
  --key-schema AttributeName=id,KeyType=HASH \
  --billing-mode PAY_PER_REQUEST \
  --global-secondary-indexes \
      '[{"IndexName":"customer-index","KeySchema":[{"AttributeName":"customerName","KeyType":"HASH"}],"Projection":{"ProjectionType":"ALL"}}]' \
  --region "$REGION" >/dev/null 2>&1 && echo "  bookings : cree" || echo "  bookings : existe deja"

echo "== Buckets S3 =="
for BUCKET in "$TICKETS_BUCKET" "$REPORTS_BUCKET"; do
  if aws s3api create-bucket --bucket "$BUCKET" --region "$REGION" \
       --create-bucket-configuration LocationConstraint="$REGION" >/dev/null 2>&1; then
    echo "  $BUCKET : cree"
  else
    echo "  $BUCKET : existe deja (ou nom pris)"
  fi

  aws s3api put-public-access-block --bucket "$BUCKET" \
    --public-access-block-configuration \
      BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true

  aws s3api put-bucket-encryption --bucket "$BUCKET" \
    --server-side-encryption-configuration \
      '{"Rules":[{"ApplyServerSideEncryptionByDefault":{"SSEAlgorithm":"AES256"}}]}'
  echo "  $BUCKET : public access bloque + chiffrement SSE-S3"
done

echo ""
echo "== Termine =="
echo "ACCOUNT_ID      = $ACCOUNT_ID"
echo "TICKETS_BUCKET  = $TICKETS_BUCKET"
echo "REPORTS_BUCKET  = $REPORTS_BUCKET"
