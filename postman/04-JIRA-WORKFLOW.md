# 04 - Jira Workflow

## Create project

Login as Bob:

```http
POST /api/projects
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

```json
{
  "name": "Mobile Release",
  "description": "Coordinate the mobile release",
  "projectKey": "ACME",
  "workspaceId": 1,
  "leadId": 2
}
```

Save `id` as `PROJECT_ID`.

Retrieve:

```http
GET /api/projects/{PROJECT_ID}
GET /api/projects/key/ACME?workspaceId={WORKSPACE_ID}
GET /api/projects/workspace/{WORKSPACE_ID}
GET /api/projects
```

Update only as project creator or workspace owner:

```http
PUT /api/projects/{PROJECT_ID}
```

```json
{
  "name": "Mobile Release 2",
  "description": "Updated release scope",
  "leadId": 3
}
```

## Create issues

Supported types: `TASK`, `BUG`, `STORY`; priorities: `LOW`, `MEDIUM`, `HIGH`, `CRITICAL`.

```http
POST /api/projects/{PROJECT_ID}/issues
```

Task:

```json
{
  "title": "Prepare release checklist",
  "description": "Verify migration, smoke tests, and rollback",
  "type": "TASK",
  "priority": "HIGH",
  "assigneeId": 2,
  "dueDate": "2026-12-20"
}
```

Save `id` as `ISSUE_ID` and `issueKey` as `ISSUE_KEY`.

BUG:

```json
{
  "title": "Checkout crashes on invalid coupon",
  "description": "Invalid coupon should show validation",
  "type": "BUG",
  "priority": "CRITICAL",
  "assigneeId": 3
}
```

STORY:

```json
{
  "title": "As a shopper, I can save a payment method",
  "description": "Allow a customer to store payment details",
  "type": "STORY",
  "priority": "MEDIUM"
}
```

## Retrieve and update

```http
GET /api/projects/{PROJECT_ID}/issues/{ISSUE_ID}
GET /api/issues/key/{ISSUE_KEY}
GET /api/projects/{PROJECT_ID}/issues
GET /api/projects/{PROJECT_ID}/issues?status=IN_PROGRESS
GET /api/projects/{PROJECT_ID}/issues?priority=HIGH&page=0&size=10
GET /api/projects/{PROJECT_ID}/issues?type=BUG
GET /api/projects/{PROJECT_ID}/issues?assigneeId=3
```

Update as any active workspace member:

```http
PUT /api/projects/{PROJECT_ID}/issues/{ISSUE_ID}
```

```json
{
  "title": "Prepare release checklist",
  "description": "Include rollback verification",
  "priority": "CRITICAL",
  "type": "TASK",
  "assigneeId": 3,
  "dueDate": "2026-12-18"
}
```

Change status:

```http
PATCH /api/projects/{PROJECT_ID}/issues/{ISSUE_ID}/status
```

```json
{ "status": "IN_PROGRESS" }
```

Statuses: `TODO`, `IN_PROGRESS`, `IN_REVIEW`, `DONE`.

Delete only as issue reporter or workspace owner:

```http
DELETE /api/projects/{PROJECT_ID}/issues/{ISSUE_ID}
```

## Sprint and board

Create:

```http
POST /api/projects/{PROJECT_ID}/sprints
```

```json
{
  "name": "Release Sprint",
  "goal": "Complete and ship the release",
  "startDate": "2026-12-14",
  "endDate": "2026-12-27"
}
```

Save `id` as `SPRINT_ID`.

List sprints:

```http
GET /api/projects/{PROJECT_ID}/sprints
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

Get one sprint:

```http
GET /api/projects/{PROJECT_ID}/sprints/{SPRINT_ID}
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

Update:

```http
PUT /api/projects/{PROJECT_ID}/sprints/{SPRINT_ID}
```

```json
{
  "name": "Release Sprint A",
  "goal": "Ship stable mobile release",
  "startDate": "2026-12-14",
  "endDate": "2026-12-27"
}
```

Add issue:

```http
POST /api/projects/{PROJECT_ID}/sprints/{SPRINT_ID}/issues/{ISSUE_ID}
```

Start:

```http
PATCH /api/projects/{PROJECT_ID}/sprints/{SPRINT_ID}/start
```

Complete:

```http
PATCH /api/projects/{PROJECT_ID}/sprints/{SPRINT_ID}/complete
```

Get board:

```http
GET /api/projects/{PROJECT_ID}/board
```

Remove issue:

```http
DELETE /api/projects/{PROJECT_ID}/sprints/{SPRINT_ID}/issues/{ISSUE_ID}
```

Delete a sprint:

```http
DELETE /api/projects/{PROJECT_ID}/sprints/{SPRINT_ID}
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

Deleting a completed sprint or changing it is restricted according to service rules. Delete a sprint only after removing linked planning/backlog relationships when testing the sprint lifecycle.
