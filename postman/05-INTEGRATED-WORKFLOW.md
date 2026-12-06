# 05 - Slack and Jira Combined Workflow

The application is **not directly integrated Slack-to-Jira**. Slack and Jira are separate external integrations around the same CollabHub data.

If the UI later presents Slack-style chat and Jira-style project tracking as separate areas, they should still use the same login, workspace, workspace membership, and WebSocket account. This keeps the product unified: users move between channels and projects inside one team workspace rather than operating two independent applications.

- Slack sync is implemented between CollabHub channels/messages and mapped external Slack channels/messages.
- Jira sync is implemented between CollabHub projects/issues and mapped external Jira projects/issues.
- Slack and Jira are not automatically linked to each other.
- A Slack message may contain `relatedIssueKey`, but that field only stores key-shaped text. It does not validate or create an issue and is not stored as a Jira issue relationship.

## End-to-end sequence

1. Alice logs in and creates `Acme Delivery`.
2. Alice adds Bob and Carol.
3. Bob creates public channel `release-planning`.
4. Bob creates project `ACME`.
5. Bob creates issue `ACME-1` and assigns Carol.
6. Carol retrieves `ACME-1`.
7. Bob posts a channel message with `"relatedIssueKey": "ACME-1"`.
8. Carol changes issue status to `IN_REVIEW`.
9. Bob changes it to `DONE`.
10. Bob creates a sprint and adds `ACME-1`.
11. Bob starts/completes the sprint.

## Shared IDs

Save these across requests:

- `WORKSPACE_ID`
- `PUBLIC_CHANNEL_ID`
- `PROJECT_ID`
- `ISSUE_ID`
- `ISSUE_KEY`
- `SPRINT_ID`

## Integrated message request

```http
POST /api/channels/{PUBLIC_CHANNEL_ID}/messages
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

```json
{
  "content": "ACME-1 is blocking release and needs owner review.",
  "mentionedUserIds": [3],
  "relatedIssueKey": "ACME-1"
}
```

Then Carol executes:

```http
GET /api/issues/key/ACME-1
Authorization: Bearer <CAROL_ACCESS_TOKEN>
```

```http
PATCH /api/projects/{PROJECT_ID}/issues/{ISSUE_ID}/status
Authorization: Bearer <CAROL_ACCESS_TOKEN>
```

```json
{ "status": "IN_REVIEW" }
```

## Verification

- Message history shows the message and related key.
- Issue retrieval shows current status and assignee.
- Board reflects the issue status.
- STOMP subscriptions receive separate channel and project events.

## External integration boundary

Without mappings and credentials, this combined workflow is only normal in-app collaboration in a shared workspace.

When configured:

- Mapping a Slack channel sends CollabHub channel messages to Slack and imports Slack events back into CollabHub.
- Mapping a Jira project creates/updates external Jira issues for CollabHub issues and imports Jira issue events back into CollabHub.
- The Jira sync and Slack sync operate independently; a Slack message does not create or update Jira, and a Jira issue does not create or update Slack.
