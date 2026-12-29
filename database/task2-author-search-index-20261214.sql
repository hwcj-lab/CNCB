-- 作者对象搜索的姓名索引；仅增加索引，不修改任何整理数据或历史快照。
-- 使用当前库，重复执行不重复建索引；在线创建，不退回阻塞写入的COPY算法。
SET @author_search_index_sql = IF(
    EXISTS(SELECT 1 FROM information_schema.statistics
           WHERE table_schema=DATABASE() AND table_name='research_prepared_author'
             AND index_name='ix_prepared_author_name'),
    'SELECT ''ix_prepared_author_name already exists'' AS result',
    'ALTER TABLE research_prepared_author ADD INDEX ix_prepared_author_name(author_name), ALGORITHM=INPLACE, LOCK=NONE'
);
PREPARE author_search_index_stmt FROM @author_search_index_sql;
EXECUTE author_search_index_stmt;
DEALLOCATE PREPARE author_search_index_stmt;
