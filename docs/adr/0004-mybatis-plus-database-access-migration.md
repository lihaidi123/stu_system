# ADR 0004：数据库访问迁移到 MyBatis-Plus

## 状态

进行中（2026-12-14）。

## 决策

数据库访问统一采用 MyBatis-Plus starter；领域服务继续依赖现有 Mapper/Repository 接口，MyBatis Mapper 仅位于持久化适配层。复杂范围查询和锁语句使用自定义注解/XML，单表 CRUD 可使用 `BaseMapper`。

## 原因

统一参数绑定、映射和事务集成，减少手写 `JdbcTemplate` 行映射，同时保留现有 SQL 的权限条件、锁和 compare-and-set 语义。当前 Boot 4.0.10、Java 23 与 MyBatis-Plus 3.5.18 已在项目编译基线中使用。

## 影响

本轮先迁移审计写入并提供聚焦测试；其余 13 个适配器必须逐模块替换后，才能移除旧 JDBC 实现和 `spring-jdbc` 依赖。在全部迁移完成前，不宣称数据库访问层已整体完成。
