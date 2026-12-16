# AI write draft UI evidence (2026-12-11)

ego-browser 2.2.1 inspected the local Vue ADMIN workspace at 1348×663 using the synthetic loopback API fixture in `frontend/qa/ai-write-draft-stub.mjs` and Vite on 5199. The fixture exposes no real identity, records, MySQL, or Redis.

- `admin-drafts-incomplete-viewport.png`: student number and staff business number/username are visibly marked in card-level controls; save buttons remain disabled until required fields are entered. The authorization card shows full old/new grant names.
- `student-confirmation-dialog.png`: after entering a synthetic student number and saving, the confirmation summary shows the complete profile, separate from the model response. Keyboard focus is visible on the current-password field with a 2px outline.
- `account-temporary-password-dialog.png`: staff identifiers appear in the review summary; current account password and new temporary password have separate labeled inputs. Tab focus visibly outlines the current-password input.

Browser execution performed the student details save, opened the student confirmation dialog, saved synthetic employee identifiers, and opened the staff account confirmation dialog. The screenshots show no real personal data or credentials. They are interaction evidence only and do not claim real API/browser/database integration or multi-viewport acceptance. LeiBox searches found no suitable form-feedback component; the existing Element Plus controls were retained (see `docs/COMPONENT_SOURCES.md`).
