# Project Rules

This repository implements the student grade management system described in [docs/开发文档.md](docs/开发文档.md).

At the start of every development, repair, or review session, read this file and `docs/TASKS.md`, then consult the relevant requirements, architecture, data, API, design, or testing documents.

1. Implement independently. Do not read, search, copy, or reference any prior system source, SQL, configuration, styles, tests, or Git history. Use this specification, this repository's own artifacts, and official technology documentation.
2. Use the available Java 23 runtime with Maven; retain Spring Boot 4, Spring Security, AOP, MyBatis-Plus, Lombok, MySQL, Redis, Vue 3, JavaScript, Element Plus, Axios, and ECharts. Preserve POI, COS, and OpenAPI capabilities. Record compatibility changes in an ADR and verify the selected versions.
3. Enforce roles and data scope on the server. Teachers are limited to the intersection of authorized classes and courses; counselors to assigned classes; students to themselves. Apply the same limits to details, statistics, exports, options, batch operations, and writes.
4. Follow the documented GPA, weight, summary, ranking, and headcount rules. AOP responsibilities must be active and transactional with derived data; updates must account for old and new ownership and affected class rankings.
5. Never disable revocation, password-change invalidation, or rate limits for convenience. Cache failures must not restore revoked credentials. Never log or expose passwords, tokens, or secrets.
6. Use stable IDs for relationships, preserve credit snapshots, and maintain uniqueness, reference protection, conflict detection, and batch atomicity.
7. Rebuild the frontend independently. Keep it clear and efficient. Search LeiBox for relevant components and record sources. Review real pages with ego-browser and retain evidence.
8. At the end of each session, update `docs/TASKS.md` with completed requirement IDs, actual verification, remaining work, blockers, and next steps. Update other docs when contracts, rules, or models change.
9. Report only the verification actually performed. Do not claim unrun tests or visual reviews passed. Record reasons and impact for changes to core rules.
10. Scope work to design, implementation, local operation, and verification. Do not extend into production deployment.

