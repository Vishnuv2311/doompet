#!/usr/bin/env bash
# Backups and alerts for the Firebase project. Nothing here runs by itself: read it, fill in the three values,
# and run it once with an account that owns the project. Each step can be run again safely.
#
#   BILLING_ACCOUNT  gcloud billing accounts list
#   BUDGET           a monthly amount with its currency, e.g. 3000INR
#   ALERT_EMAIL      where alerts go
set -euo pipefail
PROJECT=reality-check-36679
: "${BILLING_ACCOUNT:?set BILLING_ACCOUNT}" "${BUDGET:?set BUDGET, e.g. 3000INR}" "${ALERT_EMAIL:?set ALERT_EMAIL}"

# 1. Firestore: point-in-time recovery (7 days, to the minute) and a daily backup kept 14 days.
#    users/{uid} holds the credits people paid for.
gcloud firestore databases update --project="$PROJECT" --database='(default)' --enable-pitr
gcloud firestore backups schedules list --project="$PROJECT" --database='(default)' | grep -q daily ||
  gcloud firestore backups schedules create --project="$PROJECT" --database='(default)' --recurrence=daily --retention=14d

# 2. Spend: email at 50%, 90% and 100% of the monthly budget (OpenAI is billed apart: set its own limit at
#    platform.openai.com, Settings, Limits).
gcloud billing budgets list --billing-account="$BILLING_ACCOUNT" | grep -q "DoomPet monthly" ||
  gcloud billing budgets create --billing-account="$BILLING_ACCOUNT" --display-name="DoomPet monthly" \
    --budget-amount="$BUDGET" --filter-projects="projects/$PROJECT" \
    --threshold-rule=percent=0.5 --threshold-rule=percent=0.9 --threshold-rule=percent=1.0

# 3. Function errors: a log metric over the functions' error logs (2nd gen functions run on Cloud Run), and an
#    email when there are more than 20 in 10 minutes.
gcloud logging metrics describe function_errors --project="$PROJECT" >/dev/null 2>&1 ||
  gcloud logging metrics create function_errors --project="$PROJECT" \
    --description="Errors logged by Cloud Functions" \
    --log-filter='resource.type="cloud_run_revision" AND severity>=ERROR'
CHANNEL=$(gcloud beta monitoring channels list --project="$PROJECT" --filter="labels.email_address=$ALERT_EMAIL" --format='value(name)' | head -1)
[ -n "$CHANNEL" ] || CHANNEL=$(gcloud beta monitoring channels create --project="$PROJECT" --display-name="DoomPet alerts" \
  --type=email --channel-labels=email_address="$ALERT_EMAIL" --format='value(name)')
POLICY=$(mktemp)
cat > "$POLICY" <<JSON
{
  "displayName": "Cloud Functions errors",
  "combiner": "OR",
  "conditions": [{
    "displayName": "More than 20 function errors in 10 minutes",
    "conditionThreshold": {
      "filter": "metric.type=\"logging.googleapis.com/user/function_errors\" AND resource.type=\"cloud_run_revision\"",
      "aggregations": [{"alignmentPeriod": "600s", "perSeriesAligner": "ALIGN_SUM", "crossSeriesReducer": "REDUCE_SUM"}],
      "comparison": "COMPARISON_GT", "thresholdValue": 20, "duration": "0s"
    }
  }],
  "notificationChannels": ["$CHANNEL"]
}
JSON
gcloud alpha monitoring policies list --project="$PROJECT" --format='value(displayName)' | grep -qx "Cloud Functions errors" ||
  gcloud alpha monitoring policies create --project="$PROJECT" --policy-from-file="$POLICY"

# 4. Reel detection: link Analytics to BigQuery in the Firebase console (Project settings, Integrations), then
#    schedule tools/ops/detect_check_alert.sql daily in the BigQuery console with email notifications on.
echo "Done. Step 4 (detect_check) is in the console: see tools/ops/detect_check_alert.sql."
