# 10 - Slack and Jira Mapping and Webhook Workflow

These endpoints require external credentials and integration accounts. They are separate from normal Slack/Jira application workflows.

## Slack channel mapping

Login as Alice, the workspace owner.

Set mapping:

```http
PUT /api/integrations/slack/channels/{PUBLIC_CHANNEL_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
Content-Type: application/json
```

```json
{
  "slackChannelId": "C0123456789"
}
```

Get mapping:

```http
GET /api/integrations/slack/channels/{PUBLIC_CHANNEL_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Delete mapping:

```http
DELETE /api/integrations/slack/channels/{PUBLIC_CHANNEL_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Only the active workspace owner can manage this mapping.

## Slack webhook

Configure Slack Events API with:

```text
POST /api/integrations/slack/events
X-Slack-Request-Timestamp: <timestamp>
X-Slack-Signature: <signature>
```

URL verification body:

```json
{
  "type": "url_verification",
  "challenge": "example-challenge"
}
```

Expected response:

```json
{
  "challenge": "example-challenge"
}
```

The endpoint is public but requires a valid Slack timestamp/signature and configured signing secret.

## Jira project mapping

Login as the workspace owner:

```http
PUT /api/integrations/jira/projects/{PROJECT_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
Content-Type: application/json
```

```json
{
  "jiraProjectKey": "EXT",
  "statuses": {
    "todo": "To Do",
    "inProgress": "In Progress",
    "inReview": "In Review",
    "done": "Done"
  }
}
```

Get mapping:

```http
GET /api/integrations/jira/projects/{PROJECT_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Delete mapping:

```http
DELETE /api/integrations/jira/projects/{PROJECT_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Only the active workspace owner can manage this mapping. Creating/updating the mapping may queue existing issues for Jira synchronization.

## Jira webhook

Configure Jira Cloud to call:

```text
POST /api/integrations/jira/webhook
X-Atlassian-Webhook-Identifier: <event-id>
X-Hub-Signature: sha256=<hex-signature>
```

Example issue event shape:

```json
{
  "webhookEvent": "jira:issue_updated",
  "issue": {
    "id": "10001",
    "key": "EXT-1",
    "fields": {
      "project": {
        "key": "EXT"
      },
      "summary": "Updated external issue",
      "description": "Updated by Jira",
      "issuetype": {
        "name": "Task"
      },
      "status": {
        "name": "In Progress"
      }
    }
  }
}
```

Expected:

```json
{ "ok": true }
```

Negative tests:
- Missing/invalid Slack or Jira signature: 401.
- Missing integration signing secret: 503.
- Ordinary workspace member calls mapping APIs: 403.
- Duplicate external Slack channel/Jira project mapping: 400.
