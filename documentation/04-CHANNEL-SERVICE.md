# 04 — Channel Service (Channels & Membership)

> Prerequisite: `00-OVERVIEW-AND-ARCHITECTURE.md` and `03-WORKSPACE-SERVICE.md`. Related: `05-MESSAGE-AND-REALTIME-SERVICE.md`.

## 1. Responsibility

A channel belongs to one workspace and provides a place for its members to exchange messages. The channel service manages channel creation, visibility, metadata, membership, and deletion.

## 2. Data model

`Channel` stores its name, optional description, privacy setting, workspace, creator, timestamps, and a set of users in its `members` collection. The collection is stored in the `channel_members` join table; there is no separate `ChannelMember` entity or repository. A newly created channel includes its creator in that set.

Channel names are checked for duplicates within a workspace by the service. Names are limited to 80 characters and descriptions to 500 characters. Channels are public by default.

## 3. Access rules

- Channel actions require an active, non-deleted user. Banned users receive a banned-user error; inactive users receive an access-denied error.
- Workspace membership is required to create a channel, list channels in a workspace, or access a channel. Suspended workspaces cannot be used.
- Public channels are visible to active members of their workspace.
- Private channels are visible only to workspace members who are also in the channel's `members` set.
- The channel creator or workspace owner may update or delete a channel and manage its members. There is no separate platform-admin override in these channel services.

`GET /api/channels` lists public channels from the caller's active, non-suspended workspaces, plus private channels where the caller is a channel member. Listing by workspace applies the same public/private visibility rule.

## 4. Channel operations

### Create

`POST /api/channels` validates the caller, requires an active workspace membership, rejects a suspended workspace or duplicate workspace channel name, and adds the creator to the channel's member set.

### Update

`PUT /api/channels/{id}` allows the channel creator or workspace owner to update non-null name, description, or privacy fields. A duplicate name in the same workspace is rejected.

### Delete

`DELETE /api/channels/{id}` is limited to the creator or workspace owner. A channel with messages cannot be deleted: the API returns HTTP `409 Conflict` and preserves the channel and its history. When a channel has no messages, any Slack channel mapping and associated Slack message mappings are removed before the channel.

## 5. Membership operations

- `POST /api/channels/{channelId}/members` allows the channel creator or workspace owner to add an active member of the same workspace. This operation is accepted for public and private channels; for public channels, workspace membership still determines visibility.
- `DELETE /api/channels/{channelId}/members` accepts a JSON body containing `userId`. The channel creator, workspace owner, or the member themselves may remove a channel member. The creator is not specially protected from removal.
- `GET /api/channels/{channelId}/members` requires workspace membership; private channels additionally require the requester to be a channel member.

The member response includes member and channel details and an `addedAt` timestamp generated when the response is built; membership timestamps are not stored separately.

## 6. Endpoint reference

| Method | Path | Behavior |
|---|---|---|
| `POST` | `/api/channels` | Create a channel; body includes `name`, `workspaceId`, and optional privacy/description fields. |
| `GET` | `/api/channels` | List visible channels across the caller's workspaces. |
| `GET` | `/api/channels/{id}` | Read a channel subject to workspace and private-channel access. |
| `GET` | `/api/channels/workspace/{workspaceId}` | List visible channels in a workspace. |
| `PUT` | `/api/channels/{id}` | Update channel metadata or privacy. |
| `DELETE` | `/api/channels/{id}` | Delete an empty channel; returns `409` if messages exist. |
| `POST` | `/api/channels/{channelId}/members` | Add a workspace member; body contains `userId`. |
| `DELETE` | `/api/channels/{channelId}/members` | Remove a member; JSON body contains `userId`. |
| `GET` | `/api/channels/{channelId}/members` | List channel members if the caller has access. |

## 7. Create workflow

```mermaid
sequenceDiagram
    participant Client
    participant ChannelController
    participant ChannelService
    participant WorkspaceRepository
    participant WorkspaceMemberRepository
    participant ChannelRepository

    Client->>ChannelController: POST /api/channels
    ChannelController->>ChannelService: createChannel(request, callerEmail)
    ChannelService->>ChannelService: require active caller
    ChannelService->>WorkspaceRepository: find workspace
    ChannelService->>WorkspaceMemberRepository: verify active workspace membership
    ChannelService->>ChannelRepository: reject duplicate name, save channel
    ChannelService-->>ChannelController: ChannelResponseDTO
    ChannelController-->>Client: 201 Created
```
