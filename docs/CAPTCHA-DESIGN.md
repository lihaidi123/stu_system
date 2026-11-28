# Login CAPTCHA Design

Updated: 2026-11-28

## Status

Approved implementation contract for AUTH-02 and the CAPTCHA portion of QA-02. The design was approved on 2026-11-28; implementation and verification status is recorded in `docs/TASKS.md`.

## Scope and Existing Behavior

Before this implementation, `AuthController` had no challenge endpoint, `LoginRequest` contained only identifier/password, and `App.vue` submitted only those two fields. `IdentityService.authenticate` applies account/alias-scoped Redis lockout and clears the failure counter only after successful password authentication; Redis failures fail closed as `RATE_LIMIT_UNAVAILABLE`.

## Proposed Contract

### Issue a challenge

`GET /api/v1/auth/captcha` is public and returns the existing success envelope:

```json
{
  "success": true,
  "data": {
    "challengeId": "opaque-random-id",
    "image": "data:image/png;base64,...",
    "expiresAt": "RFC-3339 timestamp"
  }
}
```

- Generate a cryptographically random challenge ID and a five-character case-insensitive alphanumeric answer, excluding visually ambiguous characters.
- Render the answer as a PNG image in memory. Do not expose answer text in JSON, logs, exception messages, browser storage, or tracked test fixtures.
- Store only a per-challenge salted SHA-256 answer digest in Redis, with a 120-second TTL. No database migration is needed.
- Limit issuance to 10 requests per client IP in a rolling 60-second window using an atomic Redis operation. Return HTTP 429 `CAPTCHA_RATE_LIMITED` when exceeded. Derive the client IP only from the direct remote address unless trusted proxy configuration is explicitly established; do not trust arbitrary forwarding headers.
- Redis errors return HTTP 503 `RATE_LIMIT_UNAVAILABLE`; do not issue an unverifiable challenge or disable existing login throttling.

### Verify during login

Extend `POST /api/v1/auth/login` with required `challengeId` and `captchaAnswer` fields.

- Validate identifier/password presence and all field length bounds before Redis access. Missing/blank or malformed challenge fields are mapped to the same `CAPTCHA_INVALID` as unknown/expired/reused challenges.
- Atomically read and delete the challenge before comparing the submitted answer. A correct, incorrect, expired, or concurrently submitted challenge can be consumed at most once. Wrong answers do not leave a retryable challenge.
- Use a constant-time digest comparison after normalizing the answer. Missing, expired, reused, and incorrect challenges all return HTTP 401 `CAPTCHA_INVALID` with the same safe message, avoiding challenge-state distinctions.
- Only after a valid CAPTCHA call the existing `IdentityService.authenticate`; account lookup, password checks, fifth-failure lockout, success counter clearing, and Redis fail-closed behavior remain in force.
- CAPTCHA failure never clears login counters and never authenticates a password. It does not itself increment the account password-failure counter; fresh challenges remain bounded by the issuance limit. An already locked account remains locked when CAPTCHA succeeds.
- Refresh the displayed challenge after every failed login attempt. Do not persist the challenge answer or challenge secret in local/session storage.

## Error Contract

| HTTP | Code | Condition |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Identifier/password missing or fields exceed their maximum length |
| 401 | `CAPTCHA_INVALID` | Wrong, unknown, expired, or already consumed challenge |
| 401 | `UNAUTHORIZED` | Existing generic account/password/locked-account failure after valid CAPTCHA |
| 429 | `CAPTCHA_RATE_LIMITED` | Per-IP challenge issuance limit reached |
| 503 | `RATE_LIMIT_UNAVAILABLE` | Redis cannot enforce issuance, challenge consumption, or existing login lockout |

Responses and logs must not reveal the answer, digest, password, whether an account exists, or whether a challenge was expired versus reused.

## Verification Matrix

- Unit: answer generation excludes ambiguous characters; image response contains no answer; digest is not stored in plaintext; answer normalization and length validation.
- Redis: successful issue/consume; wrong answer consumes; expiry; replay; two concurrent submissions yield at most one success; issuance window and reset; Redis outage returns 503.
- Authentication integration: CAPTCHA rejection occurs before password authentication; CAPTCHA failure does not clear or increment existing password counters; valid CAPTCHA preserves fifth-password-failure lockout and success clearing; unknown and known identifiers receive the same safe CAPTCHA error.
- Browser: fetch and display image; refresh after failed submission; submit all four login fields; show stable error and retain only appropriate non-secret identifier input; inspect login layout at 1440x900, 1280x800, and 768x1024.
- Use a dedicated disposable Redis endpoint/namespace and synthetic account. No static answer, tracked secret, production-like credential, or destructive use of `stu_system`.

## Implementation Notes

The implementation uses Java2D/ImageIO to render PNG in memory, stores a per-challenge salted SHA-256 digest in Redis for 120 seconds, uses a Redis sorted set and Lua to enforce the rolling issuance window, and uses a separate Lua GET/DEL operation to consume a challenge atomically before the constant-time digest comparison. The request IP comes from the servlet remote address; forwarded headers are not consulted. The browser refreshes the challenge after every failed login and does not persist its ID or answer.

The implementation is accepted only to the extent of evidence listed in `docs/TASKS.md`; focused Redis tests do not by themselves establish full browser/API acceptance.
