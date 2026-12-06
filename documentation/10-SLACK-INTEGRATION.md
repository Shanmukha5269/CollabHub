# 10 — Slack Integration

## What this integration means

This integration means that a CollabHub channel can synchronize with a real external Slack channel. It does **not** mean that Slack is integrated directly with Jira or that Slack messages create Jira issues.

The boundary is:

- CollabHub channel/message data is the internal source of collaboration.
- Slack is an optional external mirror/import target for mapped channels.
- Slack synchronization and Jira synchronization operate independently.
- A Slack message, edit, or deletion only affects the mapped CollabHub channel and the linked Slack message.
- A Jira issue or status change does not send a Slack message automatically.

The Slack integration synchronizes messages between explicitly mapped CollabHub channels and Slack channels. Credentials are supplied through environment variables; no vendor SDK or user-provided tokens are stored in the database.

## Configuration

Set these values in the backend environment (or its local `.env` file):

| Variable | Purpose |
|---|---|
| `SLACK_BOT_TOKEN` | Slack bot token with `chat:write` and the required channel history access |
| `SLACK_SIGNING_SECRET` | Slack app signing secret used to authenticate Events API requests |
| `SLACK_INTEGRATION_USER_EMAIL` | Existing active CollabHub account used as the author of imported messages |
| `SLACK_OUTBOX_POLL_INTERVAL_MS` | Optional sync queue poll interval; defaults to `3000` |

Never commit real credentials. In Slack, subscribe the app to `message.channels`; add `message.groups` if private Slack channels are mapped. Install the app and invite its bot to each mapped Slack channel. Configure the Events API request URL as:

```text
https://<backend-host>/api/integrations/slack/events
```

Slack's URL verification and event requests use the same signed endpoint. Requests with missing/invalid signatures or timestamps more than five minutes from the server clock are rejected.

The integration account must already exist, be active, and be an active member of each mapped CollabHub workspace. For private CollabHub channels it must also be a channel member. CollabHub does not create or promote this account automatically.

## Channel Mapping API

Only the owning user of a non-suspended workspace can create, inspect, or remove that workspace's mappings:

| Method | Path | Purpose |
|---|---|---|
| `PUT` | `/api/integrations/slack/channels/{channelId}` | Map a CollabHub channel to a Slack channel; body: `{"slackChannelId":"C01234567"}` |
| `GET` | `/api/integrations/slack/channels/{channelId}` | Read the channel's mapping |
| `DELETE` | `/api/integrations/slack/channels/{channelId}` | Remove the mapping |

These API calls require the normal CollabHub bearer JWT. A Slack channel can be mapped to only one CollabHub channel, and vice versa.
Changing or removing a mapping stops future sync for its existing message links; messages already posted to Slack are left there.

## Synchronization Behavior

- New CollabHub messages in mapped channels are queued transactionally and posted to Slack after the database transaction commits.
- Mapping a channel does not backfill its existing message history; only subsequent message changes are synchronized.
- CollabHub message edits and deletions are queued and applied to their linked Slack messages.
- Slack message create/edit/delete events are imported into the mapped CollabHub channel and broadcast to its authorized WebSocket subscribers.
- Imported messages use the configured integration account as their CollabHub sender; individual Slack identities are not synchronized.
- Slack Events API event IDs and external message timestamps are recorded to avoid importing the same event/message more than once.
- Failed outbound API requests are retried with exponential backoff, up to ten attempts. The original CollabHub message operation is not rolled back because Slack is unavailable.
- Slack-originated messages are not edited or deleted by the bot API. Slack only allows the app to edit/delete messages posted by that app; subsequent changes made in Slack are instead imported from Slack's events.

Threads are flattened into channel messages. Attachments, reactions, mentions, and per-user identity mapping are not synchronized. Messages exceeding CollabHub's 10,000-character limit are ignored on inbound sync. Slack formatting is retained as message text; it is not converted into CollabHub mentions or formatting.
