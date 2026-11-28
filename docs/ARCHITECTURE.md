# Architecture

## Backend Layers

The backend uses the root package `edu.stusystem` with layer packages: `controller` for REST endpoints, `dto` for transport objects, `entity/<area>` for typed domain records, `mapper/<area>` for database contracts and JDBC implementations, `service` for application workflows, `aop` for cross-cutting behavior, `filter` for bearer request authentication, `config` for framework configuration, and `common` for shared errors, request identity, and domain events. Services are grouped under `service/admin`, `service/teacher`, `service/counselor`, and `service/student` when a workflow has a primary role owner. Role-neutral capabilities live under `service/common` and are further grouped by identity, grade, audit, avatar, or file concerns. Counselor use cases are read-only entry points over the shared role-scoped student and grade query services. Test sources mirror the package structure under `src/test/java`.

Controllers bind HTTP inputs and build response envelopes. They must not own SQL, transaction coordination, or data-scope decisions. Services enforce authorization and coordinate domain rules and persistence operations. Domain records use stable IDs and immutable credit snapshots. Persistence implementations must not bypass service authorization or transaction boundaries.

The backend now has focused controllers for authentication, teaching administration, account administration, student administration/query, grades, profile/avatar, and analytics. Controllers inject the application services that own their use cases instead of routing requests through a cross-domain facade. Admin-owned workflows live under `service/admin`; grade writes and imports live under `service/teacher`; counselor read-only workflows live under `service/counselor`; student directory queries live under `service/student`. Shared identity, grade query/derivation, audit, avatar, and spreadsheet services live under `service/common/<area>`. `DomainService` remains only as a compatibility facade for legacy callers and existing integration fixtures. `GradeRecord` is the typed grade domain model; `GradeRecordRepository` and `JdbcGradeRecordRepository` provide the first persistence boundary, including transactional `FOR UPDATE` reads used by grade update/delete.

All application database operations now pass through aggregate-specific interfaces under `mapper` (`*Mapper` / `*Repository`); their JDBC implementations own SQL and row mapping. Import use cases depend directly on the account-creation and grade-write application services rather than routing writes back through the compatibility `DomainService` facade. Import services and tests use the same explicit application and persistence dependencies; they do not construct JDBC adapters. MyBatis-Plus remains available in the stack, but these mapper implementations currently use `JdbcTemplate` rather than MyBatis annotations/BaseMapper.

## Baseline

The intended architecture is a modular Spring Boot 4 application with the available Java 23 runtime and Maven. Keep HTTP controllers, application services, domain rules, persistence mappers, security, and infrastructure adapters as explicit boundaries. Use MyBatis-Plus with MySQL; Redis supports short-lived challenges and throttling, while durable revocation facts remain in MySQL. A Vue 3/Vite single-page app communicates through the versioned REST API.

## Initial Delivery Order

1. Identity and teaching foundation.
2. Grade writes and transactionally consistent derived data.
3. Imports/exports, profile and avatar storage.
4. Complete role workflows and acceptance review.

## Compatibility Decisions

See [ADR 0001](adr/0001-runtime-compatibility.md) for the verified Java 23/Spring Boot 4 build and local startup baseline. AOP grade derivation and census synchronization run in `BEFORE_COMMIT` on the originating transaction through `GradeDerivationAspect` and `DerivedDataService`. Write use cases keep `@Transactional` and `@Audited` on their directly invoked Spring service beans; compatibility facade calls delegate to those beans. Services retain authorization and business decisions; mappers implement the scoped query predicates, persistence operations, row locks, and compare-and-set writes requested by services.

## Boundaries

Authorization belongs in backend services and scoped queries, not only the UI. MySQL constraints are authoritative for uniqueness and relationships. COS is behind a storage adapter and must fail clearly when unconfigured. No production deployment design is in scope.
