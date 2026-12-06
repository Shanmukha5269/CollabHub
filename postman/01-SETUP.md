# 01 - Setup

## First admin

Set these values before startup:

```text
ADMIN_BOOTSTRAP_ENABLED=true
ADMIN_BOOTSTRAP_NAME=Platform Admin
ADMIN_BOOTSTRAP_EMAIL=admin@example.com
ADMIN_BOOTSTRAP_PASSWORD=Admin123!
```

Disable bootstrap after provisioning. Public registration always creates `USER`; the registration `role` field is not honored for promotion.

## Register accounts

Alice:

```http
POST /api/users/register
```

```json
{
  "name": "Alice Owner",
  "email": "alice@example.com",
  "password": "Alice123!",
  "role": "ADMIN"
}
```

Save `data.id` as `ALICE_ID`.

Bob:

```json
{
  "name": "Bob Member",
  "email": "bob@example.com",
  "password": "Bob123!"
}
```

Save `data.id` as `BOB_ID`.

Carol:

```json
{
  "name": "Carol Developer",
  "email": "carol@example.com",
  "password": "Carol123!"
}
```

Save `data.id` as `CAROL_ID`.

## Login

```http
POST /api/auth/login
```

```json
{
  "email": "alice@example.com",
  "password": "Alice123!"
}
```

Save `data.accessToken` and `data.refreshToken` as `ALICE_ACCESS_TOKEN` and `ALICE_REFRESH_TOKEN`. Repeat for Bob and Carol.

## Refresh

```http
POST /api/auth/refresh
```

```json
{
  "refreshToken": "<refreshToken>"
}
```

## Verify profile access

```http
GET /api/users/{ALICE_ID}
Authorization: Bearer <ALICE_ACCESS_TOKEN>
```

Try Bob's token against Alice's profile. Expect 403.
