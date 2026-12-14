-- 当前正式快照由 PreparedSnapshotService 读取 prepared 表。
-- 删除五张已回滚作者引擎残留表，以及两张旧快照关系表。
-- 执行前备份这七张表，并检查外部外键、视图、触发器及存储程序依赖。
-- 保留 research_stat_publication：当前采集同步和 RESOURCE 整理仍使用它。
-- 不关闭外键检查；存在未解除的依赖时应停止并检查，不能强制删除。
SET SESSION lock_wait_timeout = 5;
DROP TABLE IF EXISTS
  research_author_sync_queue,
  research_author_stat_member,
  research_author_detail,
  research_author_snapshot,
  research_author_projection_job,
  research_stat_dimension_candidate,
  research_stat_dimension_publication;
