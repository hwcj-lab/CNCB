-- 补齐当前 bio_portal 安装的中文字段与表注释，仅修改 COMMENT。

-- 根据执行前 SHOW CREATE TABLE 生成，保留字段类型、默认值、字符集和生成表达式。

-- 适用于当前表结构，重复执行安全；不执行旧表删除迁移，不更新业务数据。

SET NAMES utf8mb4;

SET SESSION lock_wait_timeout=5;

ALTER TABLE `bioproject_collection_job`
 MODIFY COLUMN `status` varchar(20) NOT NULL COMMENT '任务状态：RUNNING运行中、STOPPED已停止、FAILED失败、SUCCESS成功',
 MODIFY COLUMN `phase` varchar(20) NOT NULL COMMENT '采集阶段：DOWNLOAD下载固定列表、IMPORT导入原始记录、ENRICH补全文献元数据、COMPLETE完成',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `database_resource`
 MODIFY COLUMN `db_url` varchar(1000) COLLATE utf8mb4_unicode_ci DEFAULT NULL COMMENT '数据库资源的官方访问地址，用于资源推荐页的外部跳转',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `ewas_collection_job`
 MODIFY COLUMN `status` varchar(20) NOT NULL COMMENT '任务状态：RUNNING运行中、STOPPED已停止、FAILED失败、SUCCESS成功',
 MODIFY COLUMN `phase` varchar(20) NOT NULL COMMENT '采集阶段：LIST获取普通及因果文献列表、ENRICH按PMID补全元数据、COMPLETE完成',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `genbase_collection_job`
 MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态：PENDING待处理、RUNNING运行中、STOPPED已停止、SUCCESS成功、FAILED失败',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `gsa_collection_job`
 MODIFY COLUMN `status` varchar(20) NOT NULL COMMENT '任务状态：RUNNING运行中、STOPPED已停止、FAILED失败、SUCCESS成功',
 MODIFY COLUMN `phase` varchar(20) NOT NULL COMMENT '采集阶段：DOWNLOAD下载固定列表、IMPORT导入原始记录、ENRICH补全文献元数据、COMPLETE完成',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `gsa_publication`
 MODIFY COLUMN `pmid` varchar(32) DEFAULT NULL COMMENT 'PubMed编号；原生文献没有PMID时为空，不按标题猜补',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `openlb_pmid_task`
 MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态：PENDING待处理、RUNNING运行中、SUCCESS成功、EMPTY无数据、FAILED失败',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `openlb_route_pending`
 MODIFY COLUMN `pmid` varchar(32) NOT NULL COMMENT '待路由文献的PubMed编号',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_database_topic`
 MODIFY COLUMN `verification_status` varchar(30) NOT NULL DEFAULT 'PENDING' COMMENT '数据库主题映射核验状态：CONFIRMED已确认、PENDING待确认、REJECTED已拒绝',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_fund_dictionary`
 MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'ENABLED' COMMENT '启用状态：ENABLED启用、DISABLED停用',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_native_collection_job`
 MODIFY COLUMN `source_code` varchar(40) NOT NULL COMMENT '原生采集来源编码：OMIX、GVM或BIOSAMPLE；各来源独立维护作业和断点',
 MODIFY COLUMN `status` varchar(20) NOT NULL COMMENT '任务状态：RUNNING运行中、PAUSED已暂停、STOPPED已停止、FAILED失败、SUCCESS成功',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_native_paper_task`
 MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态：PENDING待处理、SUCCESS成功、EMPTY无数据、NO_PMID缺少PMID、FAILED失败',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_native_record_task`
 MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态：PENDING待处理、SUCCESS成功、EMPTY无数据、UNMATCHED未匹配文献、FAILED失败',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_preparation_source_cursor`
 MODIFY COLUMN `job_id` bigint(20) NOT NULL COMMENT '所属整理任务ID，逻辑引用research_preparation_job.id',
 MODIFY COLUMN `source_code` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '本条游标对应的数据库编码',
 MODIFY COLUMN `scan_mode` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '该来源实际扫描方式：FULL或INCREMENTAL；无增量基线时可回退FULL',
 MODIFY COLUMN `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL COMMENT '该来源处理状态：PENDING待处理、RUNNING处理中、COMPLETE已完成',
 MODIFY COLUMN `from_time` datetime(6) DEFAULT NULL COMMENT '增量扫描包含的时间下界，已包含重叠窗口；全量模式为空',
 MODIFY COLUMN `until_time` datetime(6) NOT NULL COMMENT '本轮固定时间上界，不包含此时间；供增量扫描和后续基线衔接使用',
 MODIFY COLUMN `after_update_time` datetime(6) DEFAULT NULL COMMENT '最近已提交批次的更新时间游标；与after_id构成增量有序游标',
 MODIFY COLUMN `after_id` bigint(20) NOT NULL DEFAULT '0' COMMENT '最近已提交批次的来源扫描ID；同更新时间下用于稳定分页',
 COMMENT='逐来源的整理扫描计划和持久化游标；支持增量、失败重试及断点续传',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_prepared_author`
 MODIFY COLUMN `document_id` bigint(20) NOT NULL COMMENT '来源文献或资源的整理版本ID，逻辑引用research_prepared_document.id',
 MODIFY COLUMN `source_code` varchar(40) NOT NULL COMMENT '所属数据库编码；同一文献不同来源分别保留',
 MODIFY COLUMN `document_key` varchar(80) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '从document复制的文献去重候选键；全局去重时还应用identity桥接',
 MODIFY COLUMN `pmid` varchar(32) DEFAULT NULL COMMENT '从document复制的PubMed编号，可为空',
 MODIFY COLUMN `doi` varchar(500) DEFAULT NULL COMMENT '从document复制的规范化DOI，可为空',
 MODIFY COLUMN `source_url` text COMMENT '从document复制的原始跳转地址',
 MODIFY COLUMN `member_key` char(64) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '作者加机构规范化值的SHA-256摘要；与document_id组成主键，限制同篇同成员仅一条',
 MODIFY COLUMN `display_name` varchar(1000) NOT NULL COMMENT '作者姓名与机构拼接的展示文本；未知机构时仅姓名',
 MODIFY COLUMN `author_name` varchar(500) DEFAULT NULL COMMENT '解析后的作者姓名，不作为跨文献作者唯一标识',
 MODIFY COLUMN `institution_name` varchar(1000) DEFAULT NULL COMMENT '该作者对应的一个机构；未知可为空，多机构展开为多条',
 MODIFY COLUMN `author_order` int(11) DEFAULT NULL COMMENT '作者解析后的署名序号，从1开始；同作者多机构展开保留相同序号',
 MODIFY COLUMN `stat_year` int(11) DEFAULT NULL COMMENT '年份统计值；当前该维度不赋值，文献发表年份见document.pub_year',
 COMMENT='文献与作者加机构成员关系；所有数据库共用，按来源与文献版本分别去重',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_prepared_document`
 MODIFY COLUMN `id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '整理记录版本ID；各维度表document_id逻辑引用此字段',
 MODIFY COLUMN `source_code` varchar(40) NOT NULL COMMENT '所属数据库编码；相同文献可在不同来源分别保留',
 MODIFY COLUMN `source_key` varchar(1000) NOT NULL COMMENT '来源内业务唯一键，用于定位原始记录',
 MODIFY COLUMN `source_hash` char(64) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT 'source_key的SHA-256摘要；与source_code组合定位来源记录',
 MODIFY COLUMN `document_key` varchar(80) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '文献去重候选键：P为PMID，D为DOI摘要，S为来源业务键摘要；快照还应用identity桥接',
 MODIFY COLUMN `pmid` varchar(32) DEFAULT NULL COMMENT 'PubMed编号；来源未提供时为空，不通过标题猜补',
 MODIFY COLUMN `doi` varchar(500) DEFAULT NULL COMMENT '规范化DOI；未提供时为空',
 MODIFY COLUMN `title` text COMMENT '文献或资源标题',
 MODIFY COLUMN `journal_title` varchar(1000) DEFAULT NULL COMMENT '期刊名称；无期刊或纯资源记录可为空',
 MODIFY COLUMN `pub_year` int(11) DEFAULT NULL COMMENT '来源记录发表年份；未提供时为空',
 MODIFY COLUMN `source_url` text COMMENT '来源跳转地址；无PMID或DOI时也可用于访问原始资源',
 MODIFY COLUMN `record_kind` varchar(20) NOT NULL COMMENT '记录类型：PUBLICATION文献，RESOURCE无文献资源',
 MODIFY COLUMN `resource_accession` varchar(255) DEFAULT NULL COMMENT '原始资源编号；非资源记录可为空',
 MODIFY COLUMN `gsa_accessions` text COMMENT '来源保留的GSA等归档编号信息',
 MODIFY COLUMN `bioproject_accession` varchar(255) DEFAULT NULL COMMENT '来源保留的BioProject项目编号信息',
 MODIFY COLUMN `primary_flag` tinyint(1) NOT NULL COMMENT '相对source_code的归属：1本库记录，0仅作为外部关联记录收录',
 MODIFY COLUMN `content_hash` char(64) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '基本信息及解析成员结果的内容摘要；用于判断是否需要生成新版本',
 MODIFY COLUMN `seen_run` bigint(20) NOT NULL COMMENT '最近一次扫描确认该记录存在的整理任务ID；全量扫描据此识别失效记录',
 MODIFY COLUMN `valid_from` bigint(20) NOT NULL COMMENT '记录版本生效的整理修订号，包含此修订',
 MODIFY COLUMN `valid_until` bigint(20) DEFAULT NULL COMMENT '记录版本失效的整理修订号，不包含此修订；空表示当前有效版本',
 MODIFY COLUMN `active_source_hash` char(64) CHARACTER SET ascii COLLATE ascii_general_ci GENERATED ALWAYS AS ((case when (`valid_until` is null) then `source_hash` else NULL end)) STORED COMMENT '自动生成；当前有效版本取source_hash，历史版本为空；约束来源内仅一个当前版本',
 MODIFY COLUMN `source_row_id` bigint(20) DEFAULT NULL COMMENT '来源适配器提供的扫描行ID；可能编码资源/文献类型，不一定等于原表物理ID',
 COMMENT='整理后的来源文献或资源基本信息；按来源保留并记录历史版本，不保存完整原始JSON',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_prepared_fund`
 MODIFY COLUMN `document_id` bigint(20) NOT NULL COMMENT '来源文献或资源的整理版本ID，逻辑引用research_prepared_document.id',
 MODIFY COLUMN `source_code` varchar(40) NOT NULL COMMENT '所属数据库编码；同一文献不同来源分别保留',
 MODIFY COLUMN `document_key` varchar(80) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '从document复制的文献去重候选键；全局去重时还应用identity桥接',
 MODIFY COLUMN `pmid` varchar(32) DEFAULT NULL COMMENT '从document复制的PubMed编号，可为空',
 MODIFY COLUMN `doi` varchar(500) DEFAULT NULL COMMENT '从document复制的规范化DOI，可为空',
 MODIFY COLUMN `source_url` text COMMENT '从document复制的原始跳转地址',
 MODIFY COLUMN `member_key` char(64) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '资助方规范化值的SHA-256摘要；与document_id组成主键，限制同篇同成员仅一条',
 MODIFY COLUMN `display_name` varchar(1000) NOT NULL COMMENT '资助方的展示文本',
 MODIFY COLUMN `author_name` varchar(500) DEFAULT NULL COMMENT '作者姓名；当前该维度不赋值，保留通用成员结构',
 MODIFY COLUMN `institution_name` varchar(1000) DEFAULT NULL COMMENT '作者所属机构；当前该维度不赋值，机构维度名称存display_name',
 MODIFY COLUMN `author_order` int(11) DEFAULT NULL COMMENT '作者解析后的署名序号；当前该维度不赋值，非排名',
 MODIFY COLUMN `stat_year` int(11) DEFAULT NULL COMMENT '年份统计值；当前该维度不赋值，文献发表年份见document.pub_year',
 COMMENT='文献与资助方成员关系；所有数据库共用，按来源与文献版本分别去重',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_prepared_identity`
 MODIFY COLUMN `revision` bigint(20) NOT NULL COMMENT '所属成功整理修订号，对应research_preparation_job.id',
 MODIFY COLUMN `doi` varchar(500) NOT NULL COMMENT '规范化DOI；与revision组成主键',
 MODIFY COLUMN `pmid` varchar(32) DEFAULT NULL COMMENT '该DOI明确无歧义对应的PMID；无法唯一确定或没有PMID时为空',
 COMMENT='按整理修订冻结的DOI到PMID桥接；用于总统计跨来源文献去重',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_prepared_institution`
 MODIFY COLUMN `document_id` bigint(20) NOT NULL COMMENT '来源文献或资源的整理版本ID，逻辑引用research_prepared_document.id',
 MODIFY COLUMN `source_code` varchar(40) NOT NULL COMMENT '所属数据库编码；同一文献不同来源分别保留',
 MODIFY COLUMN `document_key` varchar(80) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '从document复制的文献去重候选键；全局去重时还应用identity桥接',
 MODIFY COLUMN `pmid` varchar(32) DEFAULT NULL COMMENT '从document复制的PubMed编号，可为空',
 MODIFY COLUMN `doi` varchar(500) DEFAULT NULL COMMENT '从document复制的规范化DOI，可为空',
 MODIFY COLUMN `source_url` text COMMENT '从document复制的原始跳转地址',
 MODIFY COLUMN `member_key` char(64) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '机构规范化值的SHA-256摘要；与document_id组成主键，限制同篇同成员仅一条',
 MODIFY COLUMN `display_name` varchar(1000) NOT NULL COMMENT '机构的展示文本',
 MODIFY COLUMN `author_name` varchar(500) DEFAULT NULL COMMENT '作者姓名；当前该维度不赋值，保留通用成员结构',
 MODIFY COLUMN `institution_name` varchar(1000) DEFAULT NULL COMMENT '作者所属机构；当前该维度不赋值，机构维度名称存display_name',
 MODIFY COLUMN `author_order` int(11) DEFAULT NULL COMMENT '作者解析后的署名序号；当前该维度不赋值，非排名',
 MODIFY COLUMN `stat_year` int(11) DEFAULT NULL COMMENT '年份统计值；当前该维度不赋值，文献发表年份见document.pub_year',
 COMMENT='文献与机构成员关系；所有数据库共用，按来源与文献版本分别去重',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_prepared_snapshot`
 MODIFY COLUMN `snapshot_id` bigint(20) unsigned NOT NULL COMMENT '统计快照ID，逻辑引用research_stat_snapshot.id',
 MODIFY COLUMN `preparation_revision` bigint(20) NOT NULL COMMENT '快照读取的整理修订号，逻辑引用research_preparation_job.id',
 MODIFY COLUMN `source_names_json` text NOT NULL COMMENT '快照生成时冻结的数据库编码与显示名称映射，JSON',
 MODIFY COLUMN `topic_scopes_json` text NOT NULL COMMENT '快照生成时冻结的总统计主题与数据库来源范围映射，JSON',
 COMMENT='快照输入配置；固定整理修订、来源名称和数据库主题映射，不保存统计结果明细',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_prepared_topic`
 MODIFY COLUMN `document_id` bigint(20) NOT NULL COMMENT '来源文献或资源的整理版本ID，逻辑引用research_prepared_document.id',
 MODIFY COLUMN `source_code` varchar(40) NOT NULL COMMENT '所属数据库编码；同一文献不同来源分别保留',
 MODIFY COLUMN `document_key` varchar(80) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '从document复制的文献去重候选键；全局去重时还应用identity桥接',
 MODIFY COLUMN `pmid` varchar(32) DEFAULT NULL COMMENT '从document复制的PubMed编号，可为空',
 MODIFY COLUMN `doi` varchar(500) DEFAULT NULL COMMENT '从document复制的规范化DOI，可为空',
 MODIFY COLUMN `source_url` text COMMENT '从document复制的原始跳转地址',
 MODIFY COLUMN `member_key` char(64) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '关键词或MeSH主题规范化值的SHA-256摘要；与document_id组成主键，限制同篇同成员仅一条',
 MODIFY COLUMN `display_name` varchar(1000) NOT NULL COMMENT '关键词或MeSH主题的展示文本',
 MODIFY COLUMN `author_name` varchar(500) DEFAULT NULL COMMENT '作者姓名；当前该维度不赋值，保留通用成员结构',
 MODIFY COLUMN `institution_name` varchar(1000) DEFAULT NULL COMMENT '作者所属机构；当前该维度不赋值，机构维度名称存display_name',
 MODIFY COLUMN `author_order` int(11) DEFAULT NULL COMMENT '作者解析后的署名序号；当前该维度不赋值，非排名',
 MODIFY COLUMN `stat_year` int(11) DEFAULT NULL COMMENT '年份统计值；当前该维度不赋值，文献发表年份见document.pub_year',
 COMMENT='文献与关键词或MeSH主题成员关系；所有数据库共用，按来源与文献版本分别去重',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_prepared_year`
 MODIFY COLUMN `document_id` bigint(20) NOT NULL COMMENT '来源文献或资源的整理版本ID，逻辑引用research_prepared_document.id',
 MODIFY COLUMN `source_code` varchar(40) NOT NULL COMMENT '所属数据库编码；同一文献不同来源分别保留',
 MODIFY COLUMN `document_key` varchar(80) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '从document复制的文献去重候选键；全局去重时还应用identity桥接',
 MODIFY COLUMN `pmid` varchar(32) DEFAULT NULL COMMENT '从document复制的PubMed编号，可为空',
 MODIFY COLUMN `doi` varchar(500) DEFAULT NULL COMMENT '从document复制的规范化DOI，可为空',
 MODIFY COLUMN `source_url` text COMMENT '从document复制的原始跳转地址',
 MODIFY COLUMN `member_key` char(64) CHARACTER SET ascii COLLATE ascii_general_ci NOT NULL COMMENT '年份规范化值的SHA-256摘要；与document_id组成主键，限制同篇同成员仅一条',
 MODIFY COLUMN `display_name` varchar(1000) NOT NULL COMMENT '年份的展示文本',
 MODIFY COLUMN `author_name` varchar(500) DEFAULT NULL COMMENT '作者姓名；当前该维度不赋值，保留通用成员结构',
 MODIFY COLUMN `institution_name` varchar(1000) DEFAULT NULL COMMENT '作者所属机构；当前该维度不赋值，机构维度名称存display_name',
 MODIFY COLUMN `author_order` int(11) DEFAULT NULL COMMENT '作者解析后的署名序号；当前该维度不赋值，非排名',
 MODIFY COLUMN `stat_year` int(11) DEFAULT NULL COMMENT '用于年度聚合的有效发表年份；同一文献去重后只计一个年份',
 COMMENT='文献与年份成员关系；所有数据库共用，按来源与文献版本分别去重',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_relation_crawl_job`
 MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态：PENDING待处理、RUNNING运行中、PAUSED已暂停、SUCCESS成功、FAILED失败、STOPPED已停止',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_relation_crawl_queue`
 MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '任务状态：PENDING待处理、RUNNING运行中、SUCCESS成功、EMPTY无数据、FAILED失败',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_stat_publication`
 MODIFY COLUMN `pmid` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci DEFAULT NULL COMMENT '整合记录保留的PubMed编号；来源未提供时为空',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_stat_snapshot`
 MODIFY COLUMN `status` varchar(20) NOT NULL COMMENT '快照状态：BUILDING生成中、SUCCESS成功发布、FAILED失败、STOPPED已停止',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `research_topic_category`
 MODIFY COLUMN `status` varchar(20) NOT NULL DEFAULT 'ENABLED' COMMENT '启用状态：ENABLED启用、DISABLED停用',
 ALGORITHM=INPLACE, LOCK=NONE;

-- 修正中文标题与工具说明字段沿用的旧注释。
SET NAMES utf8mb4;

SET SESSION lock_wait_timeout=5;

ALTER TABLE `database_resource`
 MODIFY COLUMN `db_zh_title` text COLLATE utf8mb4_unicode_ci COMMENT '数据库中文标题',
 ALGORITHM=INPLACE, LOCK=NONE;

ALTER TABLE `online_tool`
 MODIFY COLUMN `bt_en_description` text COLLATE utf8mb4_unicode_ci COMMENT '工具英文说明',
 MODIFY COLUMN `bt_en_title` text COLLATE utf8mb4_unicode_ci COMMENT '工具英文标题',
 MODIFY COLUMN `bt_zh_description` text COLLATE utf8mb4_unicode_ci COMMENT '工具中文说明',
 MODIFY COLUMN `bt_zh_title` text COLLATE utf8mb4_unicode_ci COMMENT '工具中文标题',
 ALGORITHM=INPLACE, LOCK=NONE;
