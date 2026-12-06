# 11 — Jira Integration

## What this integration means

This integration means that a CollabHub project can synchronize with a real external Jira project. It does **not** mean that Jira is integrated directly with Slack or that Jira issues automatically become Slack channel messages.

The boundary is:

- CollabHub project/issue data is the internal source of project management.
- Jira is an optional external mirror/import target for mapped projects.
- Jira synchronization and Slack synchronization operate independently.
- A Jira issue, edit, or status change only affects the mapped CollabHub project and the linked Jira issue.
- A Slack message or channel event does not create or update a Jira issue automatically.

The Jira Cloud integration synchronizes issues between explicitly mapped CollabHub projects and Jira projects. Jira API credentials and webhook secrets are configured through the backend environment; user tokens are not stored in the database.

## Configuration

Set these values in the backend environment (or its local `.env` file):

| Variable | Purpose |
|---|---|
| `JIRA_BASE_URL` | Jira Cloud site origin, such as `https://your-domain.atlassian.net` |
| `JIRA_EMAIL` | Email address for the Jira account that owns the API token |
| `JIRA_API_TOKEN` | Jira API token with permission to browse, create, edit, search, and transition issues in mapped projects |
| `JIRA_WEBHOOK_SECRET` | Shared secret configured on the Jira webhook; used to verify `X-Hub-Signature` |
| `JIRA_INTEGRATION_USER_EMAIL` | Existing active CollabHub account used to report issues imported from Jira |
| `JIRA_OUTBOX_POLL_INTERVAL_MS` | Optional sync queue poll interval; defaults to `3000` |

Never commit real credentials. The CollabHub integration account must already exist, be active, and be an active member of each mapped workspace. CollabHub does not create or promote this account automatically.

## Project Mapping API

Only the owning user of a non-suspended workspace can create, inspect, or remove that workspace's mappings:

| Method | Path | Purpose |
|---|---|---|
| `PUT` | `/api/integrations/jira/projects/{projectId}` | Map a CollabHub project and configure its four Jira status names |
| `GET` | `/api/integrations/jira/projects/{projectId}` | Read the project's mapping |
| `DELETE` | `/api/integrations/jira/projects/{projectId}` | Remove the mapping |

These API calls require the normal CollabHub bearer JWT. Example request:

```json
{
  "jiraProjectKey": "PLAT",
  "statuses": {
    "todo": "Open",
    "inProgress": "In Progress",
    "inReview": "In Review",
    "done": "Done"
  }
}
```

Jira status names are configured separately for each project, must be distinct, and must match the Jira workflow's status names. Status transitions are applied only when Jira exposes a direct transition to the configured target; an unavailable transition is reported and retried rather than silently ignored. Creating or changing a mapping queues the project's existing issues for sync. Changing/removing a mapping removes local issue links but does not delete issues already in Jira.

## Webhook Setup

Configure a Jira webhook to send issue-created and issue-updated events to:

```text
https://<backend-host>/api/integrations/jira/webhook
```

Set its secret to the same value as `JIRA_WEBHOOK_SECRET`, and ensure the webhook includes the full issue body (do not exclude the body) so CollabHub can map fields and status. Jira signs the raw JSON body with HMAC-SHA256 in `X-Hub-Signature` (`sha256=<hex>`); invalid signatures are rejected. `X-Atlassian-Webhook-Identifier` is required for delivery deduplication.

## Synchronization Behavior

- New CollabHub issues, issue edits, and status changes in mapped projects are queued transactionally and sent to Jira after the database transaction commits.
- New Jira issues and subsequent edits/status changes in mapped projects are imported and broadcast to the existing project WebSocket topic. Inbound updates do not enqueue outbound events, preventing synchronization loops.
- Jira-originated issues use the configured active integration account as their CollabHub reporter. Individual Jira assignees are not synchronized.
- A randomly generated `collabhub_sync_<UUID>` Jira label identifies issues created by CollabHub, makes create retries idempotent, and allows Jira webhooks arriving before the local link is saved to be matched. The label is retained on the Jira issue.
- Jira issue descriptions are converted between CollabHub plain text and Jira's Atlassian Document Format. Jira issue types `Task`, `Bug`, and `Story` are supported; priorities map to `Low`, `Medium`, `High`, and `Highest` (`Highest` maps to CollabHub `CRITICAL`).
- Issue deletion is intentionally not synchronized. Deleting a CollabHub issue removes its local Jira link and pending outbox work but leaves the Jira issue untouched.
- Failed outbound API requests retry with exponential backoff up to ten attempts. The original CollabHub issue operation is not rolled back because Jira is unavailable.
- Attachments, comments, reactions, and assignee identity synchronization are not included.

The integration has automated tests for mapping authorization/statuses, webhook signatures, event deduplication, and inbound issue parsing. A live Jira site and credentials are still required to verify a real workspace end to end.
