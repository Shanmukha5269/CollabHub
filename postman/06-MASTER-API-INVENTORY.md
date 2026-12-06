# 06 - Master API Inventory

`Auth` means bearer authentication. Role restrictions are service-level restrictions even where Spring Security only requires authentication.

## Authentication and users

| Method and URL | Auth / role | Request | Expected |
|---|---|---|---|
| `POST /api/users/register` | Public | name, email, password, optional role | 201; creates USER |
| `POST /api/auth/login` | Public | email, password | accessToken and refreshToken |
| `POST /api/auth/refresh` | Public | refreshToken | replacement auth data |
| `GET /api/users/{id}` | Auth; self or ADMIN | none | profile |
| `PUT /api/users/{id}` | Auth; self or ADMIN | `UserUpdateDTO` | profile |
| `DELETE /api/users/{id}` | Auth; self or ADMIN | none | deletion response |

## Workspaces

| Method and URL | Auth / role | Request | Expected |
|---|---|---|---|
| `POST /api/workspaces` | Active USER/ADMIN | name, description | 201; caller OWNER |
| `GET /api/workspaces` | Authenticated | none | accessible workspaces |
| `GET /api/workspaces/{id}` | Workspace member or ADMIN where supported | none | workspace |
| `PUT /api/workspaces/{id}` | Owner or ADMIN | name, description | workspace |
| `DELETE /api/workspaces/{id}` | Owner or ADMIN | none | 204 |
| `POST /api/workspaces/{workspaceId}/members` | Owner or ADMIN | userId, role=MEMBER | 201 member |
| `GET /api/workspaces/{workspaceId}/members` | Workspace member | none | member list |
| `GET /api/workspaces/{workspaceId}/members/{userId}` | Workspace member | none | member |
| `PUT /api/workspaces/{workspaceId}/transfer-ownership` | Current workspace owner only | newOwnerUserId | updated owner/member |
| `DELETE /api/workspaces/{workspaceId}/members/{userId}` | Owner or ADMIN | none | 204 |

## Channels

| Method and URL | Auth / role | Request | Expected |
|---|---|---|---|
| `POST /api/channels` | Active workspace member | name, description, workspaceId, isPrivate | 201 channel |
| `GET /api/channels/{id}` | Workspace member; private-channel member | none | channel |
| `GET /api/channels` | Authenticated member | none | channels across workspaces |
| `GET /api/channels/workspace/{workspaceId}` | Workspace member | none | workspace channels |
| `PUT /api/channels/{id}` | Channel creator or workspace owner | name, description, isPrivate | channel |
| `DELETE /api/channels/{id}` | Channel creator or workspace owner | none | 204 |
| `POST /api/channels/{channelId}/members` | Channel creator or workspace owner | userId | 201 member |
| `DELETE /api/channels/{channelId}/members` | Channel creator, workspace owner, or target user | userId | member response |
| `GET /api/channels/{channelId}/members` | Workspace member; private-channel member | none | member list |

## Messages

| Method and URL | Auth / role | Request | Expected |
|---|---|---|---|
| `POST /api/channels/{channelId}/messages` | Accessible channel member | content, mentionedUserIds, relatedIssueKey | 201 message |
| `GET /api/channels/{channelId}/messages/{id}` | Accessible channel member | none | message |
| `GET /api/channels/{channelId}/messages?page=0&size=20` | Accessible channel member | page/size | descending message page |
| `PUT /api/channels/{channelId}/messages/{id}` | Original sender | content, mentionedUserIds | updated message |
| `DELETE /api/channels/{channelId}/messages/{id}` | Original sender | none | 204 |
| `POST /api/channels/{channelId}/messages/{id}/reactions/{emoji}` | Accessible channel member | emoji path | updated message |
| `DELETE /api/channels/{channelId}/messages/{id}/reactions/{emoji}` | Accessible channel member | emoji path | updated message |

## Projects

| Method and URL | Auth / role | Request | Expected |
|---|---|---|---|
| `POST /api/projects` | Active workspace member | name, description, projectKey, workspaceId, leadId | 201 project |
| `GET /api/projects/{id}` | Workspace member | none | project |
| `GET /api/projects/key/{key}?workspaceId={workspaceId}` | Workspace member | workspaceId query | project |
| `GET /api/projects/workspace/{workspaceId}` | Workspace member | none | project list |
| `GET /api/projects` | Active authenticated member | none | projects across workspaces |
| `PUT /api/projects/{id}` | Project creator or workspace owner | name, description, leadId | project |
| `DELETE /api/projects/{id}` | Project creator or workspace owner | none | 204 if no issue/sprint |

## Issues

| Method and URL | Auth / role | Request | Expected |
|---|---|---|---|
| `POST /api/projects/{projectId}/issues` | Active workspace member | title, description, type, priority, assigneeId, dueDate | 201 issue |
| `GET /api/projects/{projectId}/issues/{id}` | Workspace member | none | issue |
| `GET /api/issues/key/{key}` | Workspace member | none | issue |
| `GET /api/projects/{projectId}/issues` | Workspace member | optional status/priority/type/assigneeId/page/size | issue page |
| `PUT /api/projects/{projectId}/issues/{id}` | Active workspace member | optional issue fields | issue |
| `PATCH /api/projects/{projectId}/issues/{id}/status` | Active workspace member | IssueStatus | issue |
| `DELETE /api/projects/{projectId}/issues/{id}` | Issue reporter or workspace owner | none | 204 |

## Sprints and board

| Method and URL | Auth / role | Request | Expected |
|---|---|---|---|
| `POST /api/projects/{projectId}/sprints` | Active workspace member | name, goal, startDate, endDate | 201 sprint |
| `GET /api/projects/{projectId}/sprints` | Workspace member | none | sprint list |
| `GET /api/projects/{projectId}/sprints/{id}` | Workspace member | none | sprint |
| `PUT /api/projects/{projectId}/sprints/{id}` | Active workspace member | name, goal, start/end dates | sprint |
| `DELETE /api/projects/{projectId}/sprints/{id}` | Active workspace member | none | 204 |
| `PATCH /api/projects/{projectId}/sprints/{id}/start` | Active workspace member | none | active sprint |
| `PATCH /api/projects/{projectId}/sprints/{id}/complete` | Active workspace member | none | completed sprint |
| `POST /api/projects/{projectId}/sprints/{id}/issues/{issueId}` | Active workspace member | path IDs | sprint |
| `DELETE /api/projects/{projectId}/sprints/{id}/issues/{issueId}` | Active workspace member | path IDs | sprint |
| `GET /api/projects/{projectId}/board` | Workspace member | none | status columns/backlog |

## Admin

| Method and URL | Auth / role | Request | Expected |
|---|---|---|---|
| `GET /api/admin/users` | Active ADMIN | pagination/sort | user page |
| `GET /api/admin/users/{id}` | Active ADMIN | none | profile |
| `PUT /api/admin/users/{id}/promote` | Active ADMIN | none | promoted profile |
| `GET /api/admin/users/search` | Active ADMIN | query/status/role/page/size | filtered page |
| `PUT /api/admin/users/{id}/ban` | Active ADMIN | none | banned profile |
| `PUT /api/admin/users/{id}/unban` | Active ADMIN | none | active profile |
| `GET /api/admin/statistics` | Active ADMIN | none | platform statistics |
| `GET /api/admin/workspaces` | Active ADMIN | none | workspace list |
| `GET /api/admin/workspaces/statistics` | Active ADMIN | none | workspace statistics |
| `PUT /api/admin/workspaces/{workspaceId}/suspend` | Active ADMIN | reason | suspended workspace |
| `PUT /api/admin/workspaces/{workspaceId}/unsuspend` | Active ADMIN | none | unsuspended workspace |

## Slack/Jira mappings and webhooks

| Method and URL | Auth / role | Request | Expected |
|---|---|---|---|
| `PUT /api/integrations/slack/channels/{channelId}` | Active workspace OWNER | slackChannelId | Slack mapping |
| `GET /api/integrations/slack/channels/{channelId}` | Active workspace OWNER | none | Slack mapping |
| `DELETE /api/integrations/slack/channels/{channelId}` | Active workspace OWNER | none | 204 |
| `PUT /api/integrations/jira/projects/{projectId}` | Active workspace OWNER | jiraProjectKey/status mappings | Jira mapping |
| `GET /api/integrations/jira/projects/{projectId}` | Active workspace OWNER | none | Jira mapping |
| `DELETE /api/integrations/jira/projects/{projectId}` | Active workspace OWNER | none | 204 |
| `POST /api/integrations/slack/events` | Public + Slack signature | raw Slack JSON and headers | challenge or ok |
| `POST /api/integrations/jira/webhook` | Public + Jira signature | raw Jira JSON and headers | ok |

Slack mapping request:

```json
{
  "slackChannelId": "C0123456789"
}
```

Jira mapping request:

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

Admin suspend request:

```http
PUT /api/admin/workspaces/{workspaceId}/suspend
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

```json
{
  "reason": "Payment terms violation"
}
```
