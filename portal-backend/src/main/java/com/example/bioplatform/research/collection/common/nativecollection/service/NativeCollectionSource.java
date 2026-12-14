package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.common.nativecollection.model.NativeCollectionSeed;
import java.nio.file.Path;
import java.util.List;

/** 原库列表适配器；分页和HTML结构留在各数据库包，公共任务不包含站点解析分支。 */
public interface NativeCollectionSource {
    /** 启用的固定来源编码。 */
    String code();
    /** 读取当前页；OMIX使用本作业磁盘快照，其他来源保留原站分页。 */
    Page read(long page, int size, Path snapshot, NativeCollectionHttp http) throws Exception;
    /** 当前页去重后的线索、结束标记和原库总数；scannedRows保留合并/过滤前的实际扫描行数。 */
    record Page(List<NativeCollectionSeed> records, boolean complete, long total, int scannedRows) {
        /** 不需要预先合并的来源沿用原始三参数构造。 */
        public Page(List<NativeCollectionSeed> records, boolean complete, long total) {
            this(records, complete, total, records.size());
        }
    }
}
