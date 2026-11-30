# Alarms on the app metrics and SES feedback (roadmap step 18, docs/11-deployment-cicd.md).
# The app sends its metrics to the namespace NewsDigest (metrics.CloudWatchMetricsConfig); counters
# arrive as "<name>.count", gauges as "<name>.value". The instance only runs in the run window, so
# missing data is never an alarm, except for app-missing, which is about exactly that.

locals {
  # Like the backup alarm: with the run window the app only runs once a week
  app_alarm_days = local.run_window_enabled ? 7 : 1
}

resource "aws_cloudwatch_metric_alarm" "incident_open" {
  alarm_name          = "${var.name_prefix}-incident-open"
  alarm_description   = "Open incident in the process engine (docs/betrieb/alarme.md)"
  namespace           = local.metric_namespace
  metric_name         = "bpm.incidents.open.value"
  statistic           = "Maximum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 1
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.alarms.arn]
  ok_actions          = [aws_sns_topic.alarms.arn]
}

# Runs carry the topic as dimension; a Metrics Insights query covers all topics in one alarm
resource "aws_cloudwatch_metric_alarm" "run_failed" {
  alarm_name          = "${var.name_prefix}-run-failed"
  alarm_description   = "A digest run ended with status FAILED (docs/betrieb/alarme.md)"
  evaluation_periods  = 1
  threshold           = 1
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.alarms.arn]

  metric_query {
    id          = "failed"
    expression  = "SELECT SUM(\"digest.run.count\") FROM SCHEMA(\"${local.metric_namespace}\", status, topic) WHERE status = 'FAILED'"
    period      = 300
    return_data = true
  }
}

resource "aws_cloudwatch_metric_alarm" "budget_warning" {
  alarm_name          = "${var.name_prefix}-budget-warning"
  alarm_description   = "The AI spending reached the warn threshold of the monthly budget (docs/betrieb/alarme.md)"
  namespace           = local.metric_namespace
  metric_name         = "budget.warning.count"
  statistic           = "Sum"
  period              = 300
  evaluation_periods  = 1
  threshold           = 1
  comparison_operator = "GreaterThanOrEqualToThreshold"
  treat_missing_data  = "notBreaching"
  alarm_actions       = [aws_sns_topic.alarms.arn]
}

# The incident gauge is sent every minute while the app runs, so it doubles as heartbeat: without
# it the app did not start, crashed or cannot send metrics. An HTTP health check from outside would
# alarm every time the instance is stopped (ADR-019, addendum 2).
resource "aws_cloudwatch_metric_alarm" "app_missing" {
  alarm_name          = "${var.name_prefix}-app-missing"
  alarm_description   = "The app sent no metrics within the last ${local.app_alarm_days * 24} hours (docs/betrieb/alarme.md)"
  namespace           = local.metric_namespace
  metric_name         = "bpm.incidents.open.value"
  statistic           = "SampleCount"
  period              = 86400
  evaluation_periods  = local.app_alarm_days
  datapoints_to_alarm = local.app_alarm_days
  threshold           = 1
  comparison_operator = "LessThanThreshold"
  treat_missing_data  = "breaching"
  alarm_actions       = [aws_sns_topic.alarms.arn]
  ok_actions          = [aws_sns_topic.alarms.arn]
}

# --- SES: bounces and complaints go to the alarm topic ---

resource "aws_ses_identity_notification_topic" "feedback" {
  for_each = toset(["Bounce", "Complaint"])

  identity                 = aws_sesv2_email_identity.domain.email_identity
  notification_type        = each.key
  topic_arn                = aws_sns_topic.alarms.arn
  include_original_headers = false

  depends_on = [aws_sns_topic_policy.alarms]
}

# Bounces and complaints arrive via SNS, so SES no longer forwards them as mail
resource "aws_sesv2_email_identity_feedback_attributes" "domain" {
  email_identity           = aws_sesv2_email_identity.domain.email_identity
  email_forwarding_enabled = false

  depends_on = [aws_ses_identity_notification_topic.feedback]
}

# Default policy of the topic (account owner, which includes the CloudWatch alarms) plus SES of
# this account for the domain identity
data "aws_iam_policy_document" "alarms_topic" {
  statement {
    sid = "AccountOwner"
    actions = [
      "SNS:GetTopicAttributes",
      "SNS:SetTopicAttributes",
      "SNS:AddPermission",
      "SNS:RemovePermission",
      "SNS:DeleteTopic",
      "SNS:Subscribe",
      "SNS:ListSubscriptionsByTopic",
      "SNS:Publish",
    ]
    resources = [aws_sns_topic.alarms.arn]
    principals {
      type        = "AWS"
      identifiers = ["*"]
    }
    condition {
      test     = "StringEquals"
      variable = "AWS:SourceOwner"
      values   = [local.account_id]
    }
  }

  statement {
    sid       = "SesFeedback"
    actions   = ["SNS:Publish"]
    resources = [aws_sns_topic.alarms.arn]
    principals {
      type        = "Service"
      identifiers = ["ses.amazonaws.com"]
    }
    condition {
      test     = "StringEquals"
      variable = "AWS:SourceAccount"
      values   = [local.account_id]
    }
    condition {
      test     = "ArnLike"
      variable = "AWS:SourceArn"
      values   = ["arn:${local.partition}:ses:${var.region}:${local.account_id}:identity/${var.domain_name}"]
    }
  }
}

resource "aws_sns_topic_policy" "alarms" {
  arn    = aws_sns_topic.alarms.arn
  policy = data.aws_iam_policy_document.alarms_topic.json
}
