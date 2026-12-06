# 08 - Workspace and Profile Lifecycle

## Update and inspect a profile

Alice updates her own profile:

```http
PUT /api/users/{ALICE_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Use the fields supported by `UserUpdateDTO`:

```json
{
  "name": "Alice Workspace Owner",
  "email": "alice.updated@example.com",
  "password": "Alice456!",
  "bio": "Workspace owner and release coordinator"
}
```

After changing email, login again with the new email and replace `ALICE_ACCESS_TOKEN`.

Retrieve:

```http
GET /api/users/{ALICE_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Negative test: Carol requests or updates Alice's profile with Carol's token; expect 403.

Delete a profile only for an account you own or as an authorized admin:

```http
DELETE /api/users/{ALICE_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Do not delete the bootstrap admin because the last active administrator cannot be deleted. Test this through `/api/admin/users` with an administrator account.

## Inspect workspaces

```http
GET /api/workspaces
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Get one workspace:

```http
GET /api/workspaces/{WORKSPACE_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Update as owner or applicable global ADMIN:

```http
PUT /api/workspaces/{WORKSPACE_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

```json
{
  "name": "Acme Delivery Center",
  "description": "Updated product and engineering workspace"
}
```

Delete the workspace only after testing; it hard-deletes the workspace and memberships:

```http
DELETE /api/workspaces/{WORKSPACE_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

## Inspect individual workspace members

```http
GET /api/workspaces/{WORKSPACE_ID}/members/{BOB_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Remove Bob:

```http
DELETE /api/workspaces/{WORKSPACE_ID}/members/{BOB_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Only the workspace owner or ADMIN where implemented for workspace management can remove a member. Negative test: Bob removes Carol while Bob is not owner: 403.

## Channel lifecycle outside the basic Slack flow

Get one channel:

```http
GET /api/channels/{PUBLIC_CHANNEL_ID}
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

List channels for all workspaces:

```http
GET /api/channels
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

List channels in this workspace:

```http
GET /api/channels/workspace/{WORKSPACE_ID}
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

Update as channel creator or workspace owner:

```http
PUT /api/channels/{PUBLIC_CHANNEL_ID}
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

```json
{
  "name": "release-and-operations",
  "description": "Release and operations coordination",
  "isPrivate": false
}
```

Delete as channel creator or workspace owner:

```http
DELETE /api/channels/{PUBLIC_CHANNEL_ID}
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

Negative test: Carol updates/deletes a channel created by Bob without workspace ownership: 403.

## Project lifecycle cleanup

Delete only a project with no issues and no sprints:

```http
DELETE /api/projects/{PROJECT_ID}
Authorization: Bearer <BOB_ACCESS_TOKEN>
```

If issues or sprints exist, expect 409. Delete issues/sprints first and repeat.
