-- 增量升级：仅新增统计范围与专利计数字段，不删除或重算历史快照。
-- 先执行本脚本再启动新版后端。已有列通过information_schema判断，可重复执行。
USE bio_portal;
SET NAMES utf8mb4;
SET SESSION lock_wait_timeout=5;
SET @add_mode=IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='research_stat_snapshot' AND column_name='record_mode'),'SELECT 1',
 'ALTER TABLE research_stat_snapshot ADD COLUMN record_mode VARCHAR(24) NULL COMMENT ''快照范围：PAPER论文、RESOURCE科研数据成果、PAPER_RESOURCE两者、PATENT专利、ALL全部；空值兼容历史开关'', ALGORITHM=INSTANT');
PREPARE knowledge_stmt FROM @add_mode;
EXECUTE knowledge_stmt;
DEALLOCATE PREPARE knowledge_stmt;
SET @add_patent=IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='research_stat_snapshot' AND column_name='patent_count'),'SELECT 1',
 'ALTER TABLE research_stat_snapshot ADD COLUMN patent_count BIGINT NOT NULL DEFAULT 0 COMMENT ''明确标记为专利的去重对象数；未接入专利时为0'', ALGORITHM=INSTANT');
PREPARE knowledge_stmt FROM @add_patent;
EXECUTE knowledge_stmt;
DEALLOCATE PREPARE knowledge_stmt;
