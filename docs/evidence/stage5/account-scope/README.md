# Stage 5B Account Scope Review

Date: 2026-11-28

## Environment

- API: local Spring Boot instance on port 8191.
- Database: disposable `stu_stage4_test_scope20261128`, with Flyway V1-V5.
- Redis: temporary local process on port 16389.
- Frontend: Vite on port 5176, proxied only to the isolated API.
- Browser data: synthetic admin, teacher, and counselor accounts. The signing value and bearer token were temporary and are not saved in this directory or screenshots.

## Review

- Teacher scope dialog showed course and class selections; both were saved and remained selected after closing and reopening.
- Counselor scope dialog showed only the assigned-class section; the selected class remained selected after reopening.
- DOM inspection found one authorization table column after removing a duplicate template column.
- ego-browser's available viewport was 1620x949. The required 1440x900, 1280x800, and 768x1024 viewports remain to be reviewed.

Screenshots:

- `account-grant-dialog-1620x949.png`
- `account-grant-saved-1620x949.png`
- `counselor-class-scope-1620x949.png`

Browser scripts are `round-01.mjs` and `round-02.mjs`. They contain no credentials or token; a short-lived test signing value was supplied at invocation.
