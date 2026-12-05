# 06 — Project Service (Projects & Issue-Key Prefixes)

> Prerequisite: `00-OVERVIEW-AND-ARCHITECTURE.md` and `03-WORKSPACE-SERVICE.md`. Related: `07-ISSUE-SERVICE.md` and `08-SPRINT-AND-BOARD-SERVICE.md`.

## 1. Responsibility

A project belongs to one workspace and groups its issues and sprints. It stores a project key used as the prefix for issue identifiers, an optional project lead, and a counter used by the issue service when allocating identifiers.

## 2. Data model and validation

- Project names are limited to 100 characters; descriptions to 500 characters.
- Project keys must contain 2–10 uppercase letters. Keys are unique across CollabHub, not merely within a workspace. The service checks before saving, and the database enforces uniqueness.
- Every project has a creator and workspace. The lead is optional and must be an active member of the same workspace.
- The project response's `issueCount` is the current number of issues. The issue-key counter is separate and is not decremented when an issue is deleted.

## 3. Access and permissions

Project actions require an active, non-deleted user. Banned users receive a banned-user error; inactive users receive an access-denied error.

Active members of a non-suspended workspace can create and view projects. Only the project creator or workspace owner can update or delete a project. The assigned lead and platform administrators do not receive additional project-management permissions.

## 4. Operations

### Create

`POST /api/projects` checks workspace membership and suspension, rejects duplicate names and globally reused project keys, and optionally assigns an active workspace member as lead.

### Read

- `GET /api/projects` lists projects in all of the caller's active, non-suspended workspaces.
- `GET /api/projects/workspace/{workspaceId}` lists projects in one workspace.
- `GET /api/projects/{id}` reads a project by ID.
- `GET /api/projects/key/{key}?workspaceId={workspaceId}` reads a project by key and workspace.

Read operations require workspace membership; projects do not currently have private/public visibility.

### Update

`PUT /api/projects/{id}` allows the creator or workspace owner to change non-null name, description, or lead. A `null` `leadId` means “leave the current lead unchanged”; the current request model does not provide a way to clear an existing lead.

### Delete

`DELETE /api/projects/{id}` allows the creator or workspace owner to delete a project only when it has no issues and no sprints. If either exists, the service returns HTTP `409 Conflict` and preserves the project and its Jira integration records. For an empty project, Jira issue mappings, outbox records, and the project mapping are deleted before the project.

## 5. Endpoint reference

| Method | Path | Purpose |
|---|---|---|
| `POST` | `/api/projects` | Create a project in a workspace. |
| `GET` | `/api/projects` | List projects across the caller's workspaces. |
| `GET` | `/api/projects/{id}` | Read a project by ID. |
| `GET` | `/api/projects/key/{key}?workspaceId={workspaceId}` | Read a project by key within a workspace. |
| `GET` | `/api/projects/workspace/{workspaceId}` | List projects in one workspace. |
| `PUT` | `/api/projects/{id}` | Update name, description, or lead. |
| `DELETE` | `/api/projects/{id}` | Delete an empty project; returns `409` if issues or sprints remain. |

## 6. Issue identifiers

Issues use the format `<PROJECT_KEY>-<counter>`, such as `COLL-12`. The project key is globally unique so issue identifiers cannot collide across workspaces. The issue service increments the project's counter when it creates or imports an issue; deleting an issue does not decrement the counter, so identifiers are not intentionally reused.

`ProjectResponseDTO.issueCount` reports the number of issue rows currently in the project, rather than the counter value.
