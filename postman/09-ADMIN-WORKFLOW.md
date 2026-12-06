# 09 - Platform Administration Workflow

Login with the bootstrapped or promoted active admin:

```http
POST /api/auth/login
```

```json
{
  "email": "admin@example.com",
  "password": "Admin123!"
}
```

Save `data.accessToken` as `ADMIN_ACCESS_TOKEN`.

## User administration

List users:

```http
GET /api/admin/users?page=0&size=20&sortBy=createdAt&sortDir=desc
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

Get one user:

```http
GET /api/admin/users/{BOB_ID}
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

Search users:

```http
GET /api/admin/users/search?query=bob&status=ACTIVE&role=USER&page=0&size=20
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

Promote Bob:

```http
PUT /api/admin/users/{BOB_ID}/promote
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

No request body. Negative test: a regular USER calling this endpoint expects 403.

Ban Bob:

```http
PUT /api/admin/users/{BOB_ID}/ban
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

No request body. Administrators cannot be banned through this endpoint.

Unban Bob:

```http
PUT /api/admin/users/{BOB_ID}/unban
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

No request body.

## Statistics

```http
GET /api/admin/statistics
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

```http
GET /api/admin/workspaces
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

```http
GET /api/admin/workspaces/statistics
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

## Suspend and unsuspend workspaces

Suspend:

```http
PUT /api/admin/workspaces/{WORKSPACE_ID}/suspend
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
Content-Type: application/json
```

```json
{
  "reason": "Payment terms violation"
}
```

While suspended, workspace writes for channels, messages, projects, issues, and sprints should be rejected.

Unsuspend:

```http
PUT /api/admin/workspaces/{WORKSPACE_ID}/unsuspend
Authorization: Bearer <ADMIN_ACCESS_TOKEN>
```

No request body.

Negative test: a normal USER performs any endpoint in this file; expect 403.
