-- 完整详情元数据按整理版本冻结；旧版本留NULL，不以当前原始库回填历史内容。
SET @detail_metadata_sql = IF(
 EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema=DATABASE()
        AND table_name='research_prepared_document' AND column_name='metadata_json'),
 'SELECT ''metadata_json already exists'' AS result',
 'ALTER TABLE research_prepared_document ADD COLUMN metadata_json LONGTEXT NULL COMMENT ''整理时冻结的完整作者、资助项目、关键词、MeSH及资源关联JSON；旧版本未保存时为空'', ALGORITHM=INSTANT'
);
PREPARE detail_metadata_stmt FROM @detail_metadata_sql;
EXECUTE detail_metadata_stmt;
DEALLOCATE PREPARE detail_metadata_stmt;
