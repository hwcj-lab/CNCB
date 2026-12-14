-- MySQL 8：先在业务库执行，再启动EWAS独立采集；不采集、不回填、不删除历史文献。
USE bio_portal;
SET NAMES utf8mb4;
-- 沿用已接入的EWAS原始表结构；已有表不会被覆盖或ALTER。
CREATE TABLE IF NOT EXISTS ewas_publication LIKE openlb_publication;
CREATE TABLE IF NOT EXISTS ewas_collection_job (
 id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT COMMENT 'EWAS独立采集作业ID',
 status VARCHAR(20) NOT NULL COMMENT '任务状态：RUNNING运行中、STOPPED已停止、FAILED失败、SUCCESS成功',
 phase VARCHAR(20) NOT NULL COMMENT '采集阶段：LIST获取普通及因果文献列表、ENRICH按PMID补全元数据、COMPLETE完成',
 dataset_index INT NOT NULL DEFAULT 0 COMMENT '当前入口：0普通文献、1因果文献、2列表均完成',
 next_offset BIGINT NOT NULL DEFAULT 0 COMMENT '当前入口已提交偏移；按实际返回条数推进',
 page_size INT NOT NULL DEFAULT 100 COMMENT '本作业冻结的分页大小',
 last_page_hash CHAR(64) NULL COMMENT '最近提交页摘要，检测上游重复返回同一页',
 rows_scanned BIGINT NOT NULL DEFAULT 0 COMMENT '列表记录扫描量，含跨列表重复文献',
 rows_skipped BIGINT NOT NULL DEFAULT 0 COMMENT '没有有效PMID的列表记录量',
 metadata_processed BIGINT NOT NULL DEFAULT 0 COMMENT '已提交补全尝试量，包含再次补采',
 last_error VARCHAR(1800) NULL COMMENT '任务错误或失败项数量摘要',
 started_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '作业初次开始时间',
 completed_time DATETIME NULL COMMENT '最近一次结束时间，恢复时清空',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '进度更新时间',
 running_slot TINYINT GENERATED ALWAYS AS (CASE WHEN status='RUNNING' THEN 1 ELSE NULL END) STORED COMMENT '运行槽；唯一索引限制一个EWAS运行作业',
 UNIQUE KEY uq_ewas_running(running_slot)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='EWAS普通与因果文献独立列表采集的任务断点';
CREATE TABLE IF NOT EXISTS ewas_collection_task (
 id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT COMMENT 'PMID补全队列ID',
 job_id BIGINT UNSIGNED NOT NULL COMMENT '所属ewas_collection_job.id',
 pmid VARCHAR(32) NOT NULL COMMENT 'EWAS页面提供的PMID，同一作业内唯一',
 seed_json LONGTEXT NOT NULL COMMENT '普通和因果列表原始记录，按association/causation分别保留',
 status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/SUCCESS/EMPTY/FAILED；EMPTY仍保存页面文献',
 attempt_count INT NOT NULL DEFAULT 0 COMMENT '已提交的元数据尝试次数',
 last_error VARCHAR(1800) NULL COMMENT '单篇失败原因或正文正常缺失说明',
 completed_time DATETIME NULL COMMENT '最近处理完成时间',
 create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '首次发现时间',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最近更新时间',
 UNIQUE KEY uq_ewas_job_pmid(job_id,pmid),
 KEY idx_ewas_task_pending(job_id,status,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='EWAS主文献PMID去重队列和逐篇失败补采记录';
-- 注册既有通用来源适配器：文献由专用采集器直接写EWAS表，不依赖OpenLB是否返回cncbBanks。
INSERT INTO openlb_bank_route(bank_db,source_code,source_name,enabled)
VALUES('EWAS','EWAS','EWAS',1)
ON DUPLICATE KEY UPDATE source_code=VALUES(source_code),source_name=VALUES(source_name),enabled=1;
