# 02 - Roles and Permissions

## Global roles

| Role | Discovery | Permission |
|---|---|---|
| `USER` | Public registration | Normal workspace, channel, project, issue, sprint, message operations subject to relationship checks |
| `ADMIN` | Bootstrap or active-admin promotion | Platform admin APIs plus normal operations |

The roles actually implemented are only `USER` and `ADMIN`.

## Workspace roles

| Role | Scope | Permission |
|---|---|---|
| `OWNER` | One workspace | Manage workspace members, transfer ownership, update/delete workspace |
| `MEMBER` | One workspace | Use visible workspace resources |

These are independent of global roles.

## USER workflow

1. Create a workspace to become workspace OWNER.
2. Add Bob and Carol as MEMBER.
3. Optionally transfer workspace ownership to another active member.
4. Create channels and private-channel membership.
5. Create projects/issues/sprints.
6. Send/edit/delete owned messages.
7. React to channel messages.
8. Update issue status/details.

Bob and Carol as workspace MEMBER can create channels, projects, issues, and sprints, but cannot manage workspace membership or resources that are restricted by creator/owner rules.

## ADMIN workflow

1. Login as an admin account.
2. List/search users.
3. Promote active users.
4. Ban/unban users.
5. View platform/workspace statistics.
6. Suspend/unsuspend workspaces.

Admin APIs require the active global `ADMIN` role. Platform ADMIN status alone does not make a user a workspace member or workspace owner.
