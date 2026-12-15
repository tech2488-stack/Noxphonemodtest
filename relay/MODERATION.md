# Instacraft moderation

Players report posts, stories and comments from the phone. Moderators review reports on a website served by the relay and signed into with Discord. Reputation makes accurate reporters count for more, and keeps new or throwaway accounts from hiding anything.

## Rules

**Reputation** is a whole number from 0 to 50 (`ModerationApi.MAX_REP`) per player (Minecraft UUID). Everyone starts at 0.

**Reporting.** A player reports one item, either a post (stories are posts) or a comment, with a reason and an optional note.
- A report's **weight** is the reporter's reputation when they report. It is stored on the report.
- A player can't report their own post or comment, or an item that is already hidden.
- One report per player per item, ever. Reporting an item again, even after a decision, answers `already`.
- At most 10 reports per player in any rolling hour. More are refused with an error.
- After each new report, the relay adds up the **current** reputation of every open reporter on that item. At 100 or more (`ModerationApi.HIDE_THRESHOLD`) it hides the item (`hidden: "auto"`) and marks it **escalated**, which puts it at the top of the review queue. Two players at the maximum of 50 are enough, and any number of players at 0 never are.

**Decisions.** A moderator decides an item, and the decision applies to all of that item's open reports.
- **approve** ("Take down"): the item is hidden (`hidden: "removed"`). Every open reporter gains 1 reputation, up to 50, and their `approved` count rises.
- **reject** ("False report"): the item is restored if it was hidden by the threshold. Every open reporter's reputation is reset to 0, and their `rejected` count rises.
- **dismiss** ("Keep up"): the item is restored if hidden by the threshold. Reputation doesn't change, for reports made in good faith.

A decided report keeps its status: `approved`, `rejected` or `dismissed`.

**Moderator actions without reports:**
- hide or restore any post or comment;
- delete a post for good;
- ban or unban a player from posting and commenting (the same ban as the `gramban` console command).

Every decision and action is written to the moderation log.

**Evidence is kept while it matters:**
- A post with open reports isn't removed when its author deletes it. It is hidden (`authorDeleted: true`) until a moderator decides, then removed for good, whatever the decision.
- A story with open reports doesn't expire until it's decided.
- Each report stores a snapshot of what was reported: author UUID and name, caption or comment text, and whether it was a story or video. The dashboard can show it even after the item is gone.

## What players see

A hidden post (`"auto"` or `"removed"`) is invisible to every player, its author included:
- it's left out of the feeds, Stories, profiles and highlights;
- `g_post_get` and `g_img` for it get no answer;
- activity entries about it lose their `id`;
- likes, comments, comment likes, pins and shares on it are ignored.

A hidden comment is left out of `allComments` and of a post's `last` comments, and `comments` counts only visible comments. A pinned comment that is hidden isn't reported as pinned.

## Phone protocol

**Capability.** When moderation is on (`dashboard-port` is set), the relay's `welcome` message carries `"plusReports": true`. Phones show the Report action only when they get it, so nothing changes on relays without moderation.

**Report:**

```json
{"t": "g_report", "id": "<post id>", "cid": "<comment id, absent for a post>", "reason": "spam", "note": "optional, up to 200 characters"}
```

`reason` is one of:

| Value | Label |
|---|---|
| `spam` | Spam |
| `nudity` | Nudity or sexual content |
| `hate` | Hate speech or symbols |
| `harassment` | Bullying or harassment |
| `violence` | Violence or threats |
| `self_harm` | Suicide or self-harm |
| `scam` | Scam or fraud |
| `other` | Something else |

An unknown reason is treated as `other`.

**Answer**, unless the report is refused:

```json
{"t": "g_report_ok", "id": "<post id>", "cid": "<comment id or absent>", "status": "received"}
```

`status` is `already` when this player reported the item before. Refusals are the relay's usual `{"t": "error", "text": "..."}`:
- "You can't report your own post." (or comment);
- "That post isn't available anymore." (or comment);
- "You've sent a lot of reports. Try again later."

## Configuration

These go in `relay.properties`:

| Key | Default | Meaning |
|---|---|---|
| `dashboard-port` | `0` (off) | Loopback port of the dashboard's HTTP server. nginx serves it over HTTPS. While it's 0, moderation is off: no `plusReports`, `g_report` is ignored and nothing is held as evidence. |
| `dashboard-url` | | Public address, e.g. `https://nox.ender.best`. Discord sends moderators back to `<dashboard-url>/auth/callback`. |
| `discord-client-id` | | The Discord application's client ID. |
| `moderators` | | Comma-separated Discord user IDs allowed in, e.g. `1057049596334977065`. |
| `discord-api` | `https://discord.com` | Discord's base URL. Only the checks change it. |

**The client secret** is never in `relay.properties`. The dashboard reads it from the file `discord-client-secret` in `$CREDENTIALS_DIRECTORY`, which systemd's `LoadCredential=` provides. Without that, it reads the path in `discord-client-secret-file`. If the client ID, secret or moderator list is missing, the dashboard still starts, but only shows "Discord sign-in isn't set up yet".

## Dashboard

The HTTP server binds `127.0.0.1:<dashboard-port>` only. nginx terminates TLS for `nox.ender.best` and proxies to it.

### Signing in

1. `GET /` shows the dashboard (`dashboard/index.html`) to a signed-in moderator and `dashboard/login.html` to anyone else. The login page's button links to `/auth/login`.
2. `GET /auth/login` makes a random `state`, remembers it on the server for 10 minutes, and sets it in the cookie `nox_oauth` (HttpOnly, Secure, SameSite=Lax, Path=/auth). It then redirects (302) to `<discord-api>/oauth2/authorize?response_type=code&client_id=…&scope=identify&state=…&redirect_uri=<dashboard-url>/auth/callback`.
3. `GET /auth/callback?code=…&state=…` checks `state` against both the cookie and the server's list, once only, and refuses a mismatch with 400.
   1. It trades the code for an access token: `POST <discord-api>/api/oauth2/token`, form-encoded with `client_id`, `client_secret`, `grant_type=authorization_code`, `code` and `redirect_uri`.
   2. It reads the user with `GET <discord-api>/api/users/@me` and `Authorization: Bearer <token>`.
   3. Only a user whose `id` is in `moderators` gets a session; anyone else gets `dashboard/denied.html` with 403. The access token isn't kept.
4. **The session** is a random 32-byte token in the cookie `nox_session` (HttpOnly, Secure, SameSite=Lax, Path=/, Max-Age 12 hours). It is kept in memory, so a relay restart signs everyone out. Each session has its own random CSRF token.
5. `POST /auth/logout` needs the CSRF header. It ends the session and answers `{"ok": true}`.

### Every response

Every response carries:
- `Content-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; base-uri 'none'; form-action 'self'; frame-ancestors 'none'`
- `X-Content-Type-Options: nosniff`
- `Referrer-Policy: no-referrer`
- `X-Frame-Options: DENY`

API and image responses also send `Cache-Control: no-store`.

### Static files

`GET /assets/<name>` serves `dashboard/assets/<name>` from the jar: `app.js`, `app.css` and any images there. Names are `[A-Za-z0-9._-]+`; anything else is 404. Pages may not use inline scripts, inline event handlers, inline styles or anything outside this site.

### API

Every `/api/*` request and `/img/*` requires a session, or it gets `401 {"error": "login"}`.
- `POST` requests send JSON (`Content-Type: application/json`) and the header `X-CSRF-Token: <csrf from /api/me>`, or they get `403 {"error": "csrf"}`.
- Bad input gets `400 {"error": "…"}`, a missing item `404 {"error": "…"}`, and an item already decided `409 {"error": "…"}`.
- Times are milliseconds since 1970 (UTC).

A **person** is `{"uuid": "…", "name": "…", "rep": 0}`.

| Endpoint | Body | Answer |
|---|---|---|
| `GET /api/me` | | `{"id": "<discord id>", "name": "<discord name>", "csrf": "…"}` |
| `GET /api/stats` | | `{"open": <items with open reports>, "escalated": n, "hidden": <hidden posts>, "posts": n, "players": n, "maxRep": 50, "threshold": 100}` |
| `GET /api/queue` | | `{"items": [QueueItem]}`: escalated first (oldest escalation first), then highest `weight`, then oldest first report |
| `POST /api/decide` | `{"key": "post:abc", "decision": "approve"}` | `{"ok": true, "affected": <reports decided>}` |
| `GET /api/posts?before=&limit=&q=&filter=` | | `{"posts": [Post], "next": <ts to pass as before, or null>}`. `limit` is 1–100 (default 50). `q` matches author name or caption, ignoring case. `filter` is `all` (default), `hidden` or `stories`. Includes hidden and author-deleted posts. |
| `GET /api/post?id=` | | `{"post": Post, "comments": [Comment], "reports": [Report]}`. `reports` holds every report on the post and its comments, newest first, with `key` and `status`. |
| `POST /api/post/hide` | `{"id": "…", "hidden": true}` | `{"ok": true}` |
| `POST /api/post/delete` | `{"id": "…"}` | `{"ok": true}` |
| `POST /api/comment/hide` | `{"postId": "…", "commentId": "…", "hidden": true}` | `{"ok": true}` |
| `GET /api/players?q=&sort=rep\|name&limit=` | | `{"players": [{"uuid", "name", "rep", "approved", "rejected", "reportsOpen", "banned", "posts"}]}`. `limit` is 1–500 (default 200). |
| `POST /api/player/ban` | `{"uuid": "…", "banned": true}` | `{"ok": true}` |
| `GET /api/log?limit=` | | `{"entries": [{"ts", "moderator": {"id", "name"}, "action", "key", "detail"}]}`, newest first, `limit` 1–1000 (default 200). `action` is one of `approve`, `reject`, `dismiss`, `hide`, `restore`, `delete`, `ban`, `unban` or `auto-hide`. An `auto-hide` entry has moderator `{"id": "auto", "name": "Reputation threshold"}`. |
| `GET /img/<postId>/<k>` | | The k-th picture (0 = first) as `image/jpeg`, for hidden posts too, or 404. |

**Item keys** are `post:<postId>` or `comment:<postId>:<commentId>`.

**QueueItem:**

```json
{"key": "post:abc", "kind": "post|story|comment", "postId": "abc", "commentId": null,
 "author": {"uuid": "…", "name": "…", "rep": 0}, "text": "<caption or comment text>",
 "video": false, "pics": 1, "exists": true, "hidden": null, "authorDeleted": false,
 "escalated": false, "weight": 37, "threshold": 100, "firstTs": 0, "lastTs": 0,
 "reports": [Report]}
```

- `hidden` is `null`, `"auto"` or `"removed"`.
- `weight` is the current reputation of the open reporters, added up.
- `exists` is false once the item is gone; `text` then comes from the report snapshots.
- For a comment, `pics` and `video` describe the post it is on (`pics` is 0 once that post is gone).
- `reports` holds only this item's open reports, oldest first.

**Report:**

```json
{"id": "…", "key": "post:abc", "by": {"uuid": "…", "name": "…", "rep": 12}, "reason": "spam",
 "note": "", "ts": 0, "weight": 12, "status": "open|approved|rejected|dismissed"}
```

**Post:**

```json
{"id": "…", "by": {"uuid": "…", "name": "…", "rep": 0}, "cap": "…", "ts": 0, "story": false,
 "video": false, "pics": 1, "likes": 0, "comments": 0, "hidden": null, "authorDeleted": false,
 "openReports": 0}
```

**Comment:**

```json
{"id": "…", "by": {"uuid": "…", "name": "…", "rep": 0}, "text": "…", "ts": 0,
 "replyTo": null, "likes": 0, "hidden": null, "openReports": 0}
```

## Storage

- `relay-data/moderation.json` holds reports, reputation and the moderation log. The log keeps its newest 1,000 entries. Decided reports older than 180 days are dropped.
- Hidden state lives on the posts and comments in `relay-data/gram.json` (`hidden`, `hiddenTs`, `hiddenBy`, `authorDeleted`). Older relays ignore these fields.
- Both files are written atomically, and the relay's backup copies them with the rest of `relay-data`.
