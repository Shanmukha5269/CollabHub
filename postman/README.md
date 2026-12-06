# CollabHub Postman Implementation Guide

This directory contains executable, empty-database implementation instructions for CollabHub.

- [Setup](./01-SETUP.md)
- [Roles and permissions](./02-ROLES.md)
- [Slack workflow](./03-SLACK-WORKFLOW.md)
- [Jira workflow](./04-JIRA-WORKFLOW.md)
- [Integrated Slack + Jira workflow](./05-INTEGRATED-WORKFLOW.md)
- [Master API inventory](./06-MASTER-API-INVENTORY.md)
- [Negative tests and WebSocket](./07-NEGATIVE-TESTS-WEBSOCKET.md)
- [Workspace and profile lifecycle](./08-WORKSPACE-USER-LIFECYCLE.md)
- [Platform administration workflow](./09-ADMIN-WORKFLOW.md)
- [Slack and Jira mapping workflow](./10-INTEGRATION-MAPPINGS-WEBHOOKS.md)

Use `http://localhost:${PORT}`. For protected requests:

```text
Authorization: Bearer <accessToken>
Content-Type: application/json
```
