-- MySQL 8，先执行迁移再启动新后端；不采集、不回填、不删除历史文献。
USE bio_portal;
SET NAMES utf8mb4;
CREATE TABLE IF NOT EXISTS omix_publication LIKE openlb_publication;
CREATE TABLE IF NOT EXISTS gvm_publication LIKE openlb_publication;
CREATE TABLE IF NOT EXISTS biosample_publication LIKE openlb_publication;

-- 三个来源增加原生稳定键、代表资源编号与项目编号；已有PMID主键继续保留。
-- 通过信息架构检查列及索引，脚本可重复执行；不修改其他来源表。
SET @native_table='omix_publication';
SET @native_add='';
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=@native_table AND column_name='native_record_key'),'',', ADD COLUMN native_record_key VARCHAR(400) NULL COMMENT ''来源内PMID/DOI/标题稳定业务键；旧记录为空时仍按PMID读取'''));
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=@native_table AND column_name='native_accession'),'',', ADD COLUMN native_accession VARCHAR(100) NULL COMMENT ''代表性原库资源编号；全部资源映射见research_native_publication_resource'''));
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=@native_table AND column_name='bioproject_accession'),'',', ADD COLUMN bioproject_accession TEXT NULL COMMENT ''明确关联的BioProject编号，多个以逗号分隔；关联优先直读项目'''));
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name=@native_table AND index_name='uq_native_record_key'),'',', ADD UNIQUE KEY uq_native_record_key(native_record_key)'));
SET @native_ddl=CONCAT('ALTER TABLE ',@native_table,' MODIFY COLUMN pmid VARCHAR(32) NULL COMMENT ''来源已有PMID；为空时保留DOI或标题文献，不搜索猜补''',@native_add);
PREPARE native_stmt FROM @native_ddl;EXECUTE native_stmt;DEALLOCATE PREPARE native_stmt;
SET @native_table='gvm_publication';
SET @native_add='';
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=@native_table AND column_name='native_record_key'),'',', ADD COLUMN native_record_key VARCHAR(400) NULL COMMENT ''来源内PMID/DOI/标题稳定业务键'''));
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=@native_table AND column_name='native_accession'),'',', ADD COLUMN native_accession VARCHAR(100) NULL COMMENT ''代表GVM编号；全部映射见research_native_publication_resource'''));
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=@native_table AND column_name='bioproject_accession'),'',', ADD COLUMN bioproject_accession TEXT NULL COMMENT ''明确关联的BioProject编号，多个以逗号分隔'''));
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name=@native_table AND index_name='uq_native_record_key'),'',', ADD UNIQUE KEY uq_native_record_key(native_record_key)'));
SET @native_ddl=CONCAT('ALTER TABLE ',@native_table,' MODIFY COLUMN pmid VARCHAR(32) NULL COMMENT ''原始PMID；无PMID论文保留DOI/标题，不猜补''',@native_add);
PREPARE native_stmt FROM @native_ddl;EXECUTE native_stmt;DEALLOCATE PREPARE native_stmt;
SET @native_table='biosample_publication';
SET @native_add='';
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=@native_table AND column_name='native_record_key'),'',', ADD COLUMN native_record_key VARCHAR(400) NULL COMMENT ''来源内PMID/DOI/标题稳定业务键'''));
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=@native_table AND column_name='native_accession'),'',', ADD COLUMN native_accession VARCHAR(100) NULL COMMENT ''代表SAMC编号；全部映射见research_native_publication_resource'''));
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name=@native_table AND column_name='bioproject_accession'),'',', ADD COLUMN bioproject_accession TEXT NULL COMMENT ''明确关联的BioProject编号，多个以逗号分隔'''));
SET @native_add=CONCAT(@native_add,IF(EXISTS(SELECT 1 FROM information_schema.statistics WHERE table_schema=DATABASE() AND table_name=@native_table AND index_name='uq_native_record_key'),'',', ADD UNIQUE KEY uq_native_record_key(native_record_key)'));
SET @native_ddl=CONCAT('ALTER TABLE ',@native_table,' MODIFY COLUMN pmid VARCHAR(32) NULL COMMENT ''原始PMID；无PMID论文保留DOI/标题，不猜补''',@native_add);
PREPARE native_stmt FROM @native_ddl;EXECUTE native_stmt;DEALLOCATE PREPARE native_stmt;

CREATE TABLE IF NOT EXISTS research_native_collection_job (
 id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT COMMENT '原生来源采集作业ID',
 source_code VARCHAR(40) NOT NULL COMMENT '原生采集来源编码：OMIX、GVM或BIOSAMPLE；各来源独立维护作业和断点',
 status VARCHAR(20) NOT NULL COMMENT '任务状态：RUNNING运行中、PAUSED已暂停、STOPPED已停止、FAILED失败、SUCCESS成功',
 next_page BIGINT NOT NULL DEFAULT 1 COMMENT '下一未提交页，从1开始',
 page_size INT NOT NULL COMMENT '本作业冻结页大小',
 list_complete TINYINT(1) NOT NULL DEFAULT 0 COMMENT '原站列表是否扫描完；与补全成功不同',
 last_page_hash CHAR(64) NULL COMMENT '最近提交页摘要，检测分页重复',
 cache_file VARCHAR(1000) NOT NULL COMMENT '作业专属固定列表缓存路径，OMIX使用',
 rows_scanned BIGINT NOT NULL DEFAULT 0 COMMENT '原库文章/资源线索扫描量',
 records_processed BIGINT NOT NULL DEFAULT 0 COMMENT '线索处理尝试量，包含重试',
 publications_processed BIGINT NOT NULL DEFAULT 0 COMMENT '文献补全/更新尝试量，包含重试',
 last_error VARCHAR(1800) NULL COMMENT '整批错误或失败摘要',
 started_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '初次开始时间',
 completed_time DATETIME NULL COMMENT '最近结束时间',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最近进度提交时间',
 running_source VARCHAR(40) GENERATED ALWAYS AS (CASE WHEN status='RUNNING' THEN source_code ELSE NULL END) STORED COMMENT '每个来源独立运行槽',
 UNIQUE KEY uq_native_running(running_source),KEY idx_native_job_source(source_code,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='三个原生来源共享任务表，按来源分开运行与续传';
CREATE TABLE IF NOT EXISTS research_native_record_task (
 id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT COMMENT '原库线索队列ID',
 job_id BIGINT UNSIGNED NOT NULL COMMENT '所属采集作业ID',
 record_hash CHAR(64) NOT NULL COMMENT '原库文章/资源稳定键摘要',
 seed_json LONGTEXT NOT NULL COMMENT '文章或资源原文，保留原库编号、项目编号、来源链接',
 status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态：PENDING待处理、SUCCESS成功、EMPTY无数据、UNMATCHED未匹配文献、FAILED失败',
 attempt_count INT NOT NULL DEFAULT 0 COMMENT '已提交处理尝试数',
 last_error VARCHAR(1800) NULL COMMENT '失败或未匹配说明',
 completed_time DATETIME NULL COMMENT '最近处理结束时间',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最近状态更新时间',
 UNIQUE KEY uq_native_record(job_id,record_hash),KEY idx_native_record_pending(job_id,status,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='原库文章/资源线索；无论文资源不伪造为文献';
CREATE TABLE IF NOT EXISTS research_native_project_cache (
 id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT COMMENT '项目缓存ID',
 job_id BIGINT UNSIGNED NOT NULL COMMENT '所属采集作业ID',
 accession VARCHAR(64) NOT NULL COMMENT 'BioProject编号',
 payload LONGTEXT NULL COMMENT '项目公开出版列表、基金与机构业务字段；不含无关联系人',
 last_error VARCHAR(1800) NULL COMMENT '项目请求失败原因，续传时重试',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '缓存提交时间',
 UNIQUE KEY uq_native_project(job_id,accession)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='百万样本共享项目查询，缓存按采集作业隔离';
CREATE TABLE IF NOT EXISTS research_native_paper_task (
 id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT COMMENT '文献补全队列ID',
 job_id BIGINT UNSIGNED NOT NULL COMMENT '所属采集作业ID',
 publication_key VARCHAR(400) NOT NULL COMMENT '来源内PMID/DOI/标题稳定键',
 seed_json LONGTEXT NOT NULL COMMENT '已确认的文献信息、项目编号与基金；不重复保存海量资源编号',
 content_hash CHAR(64) NOT NULL COMMENT '去重后文献输入摘要',
 metadata_json LONGTEXT NULL COMMENT '本作业已取得元数据，增加同项目样本不重复HTTP',
 status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态：PENDING待处理、SUCCESS成功、EMPTY无数据、NO_PMID缺少PMID、FAILED失败',
 attempt_count INT NOT NULL DEFAULT 0 COMMENT '已提交补全/更新尝试数',
 last_error VARCHAR(1800) NULL COMMENT '单篇失败或详情缺失说明',
 completed_time DATETIME NULL COMMENT '最近处理结束时间',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最近更新时间',
 UNIQUE KEY uq_native_paper(job_id,publication_key),KEY idx_native_paper_pending(job_id,status,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='按文献去重的元数据补全队列';
CREATE TABLE IF NOT EXISTS research_native_publication_resource (
 id BIGINT UNSIGNED PRIMARY KEY AUTO_INCREMENT COMMENT '文献与原库资源关系ID',
 source_code VARCHAR(40) NOT NULL COMMENT '资源数据库编码',
 publication_key VARCHAR(400) NOT NULL COMMENT '来源内文献稳定键',
 pmid VARCHAR(32) NULL COMMENT '已有PMID，无标识文献为空',
 resource_accession VARCHAR(100) NOT NULL COMMENT 'OMIX/GVM/SAMC原库资源编号',
 bioproject_accessions TEXT NULL COMMENT '该文献关系中明确观察到的项目编号',
 update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最近确认时间',
 UNIQUE KEY uq_native_paper_resource(source_code,publication_key,resource_accession),
 KEY idx_native_resource_lookup(source_code,resource_accession),KEY idx_native_resource_pmid(source_code,pmid)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='所有原库资源编号映射；不在每篇文献JSON里复制海量样本清单';
INSERT INTO openlb_bank_route(bank_db,source_code,source_name,enabled)
VALUES('OMIX','OMIX','OMIX',1),('GVM','GVM','GVM',1),('BioSample','BIOSAMPLE','BioSample',1)
ON DUPLICATE KEY UPDATE source_code=VALUES(source_code),source_name=VALUES(source_name),enabled=1;
