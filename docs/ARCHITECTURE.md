# Architecture

## Backend Layers

The backend uses the root package `edu.stusystem` with layer packages: `controller` for REST endpoints, `dto` for transport objects, `entity/<area>` for typed domain records, `mapper/<area>` for database contracts and JDBC implementations, `service` for application workflows, `aop` for cross-cutting behavior, `filter` for bearer request authentication, `config` for framework configuration, and `common` for shared errors, request identity, and domain events. Test sources mirror the same package structure under `src/test/java`.

Controllers bind HTTP inputs and build response envelopes. They must not own SQL, transaction coordination, or data-scope decisions. Services enforce authorization and coordinate domain rules and persistence operations. Domain records use stable IDs and immutable credit snapshots. Persistence implementations must not bypass service authorization or transaction boundaries.

The backend now has focused controllers for authentication, teaching administration, account administration, student administration/query, grades, profile/avatar, and analytics. Application workflows live in `DomainCreateService`, `StudentService`, `GradeService`, `GradeQueryService`, `StudentQueryService`, `TeachingAdminService`, and `DerivedDataService`. `DomainService` remains as a compatibility facade for existing callers. `GradeRecord` is the typed grade domain model; `GradeRecordRepository` and `JdbcGradeRecordRepository` provide the first persistence boundary, including transactional `FOR UPDATE` reads used by grade update/delete.

All application database operations now pass through aggregate-specific interfaces under `mapper` (`*Mapper` / `*Repository`); their JDBC implementations own SQL and row mapping. Application services no longer issue SQL. A small set of compatibility constructors wraps mapper implementations for existing tests that instantiate services directly; Spring production wiring injects the interfaces. MyBatis-Plus remains available in the stack, but these mapper implementations currently use `JdbcTemplate` rather than MyBatis annotations/BaseMapper.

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
