package com.example.bioplatform.research.collection.common.nativecollection.model;

import lombok.Data;
import java.time.LocalDateTime;

/** 一个来源的一次持久化扫描；三个来源游标和运行槽相互独立。 */
@Data
public class NativeCollectionJob {
    /** 作业ID。 */
    private Long id;
    /** 固定来源编码：OMIX/GVM/BIOSAMPLE。 */
    private String sourceCode;
    /** RUNNING/PAUSED/STOPPED/FAILED/SUCCESS。 */
    private String status;
    /** 下一个未提交的列表页号，从1开始。 */
    private Long nextPage;
    /** 本作业冻结的页大小。 */
    private Integer pageSize;
    /** 是否已读到原库列表末尾，不代表文献补全全部成功。 */
    private Boolean listComplete;
    /** 上一提交页的摘要，用于阻止上游忽略分页而重复第一页。 */
    private String lastPageHash;
    /** OMIX固定列表文件；其他来源也保留任务专属安全路径。 */
    private String cacheFile;
    /** 累计提交的列表行数。 */
    private Long rowsScanned;
    /** 累计资源/文章线索处理次数，包括失败后的重试。 */
    private Long recordsProcessed;
    /** 累计文献补全/更新尝试量，与去重文献数量不同。 */
    private Long publicationsProcessed;
    /** 最近的整批错误或失败摘要。 */
    private String lastError;
    /** 首次开始与最近结束时间。 */
    private LocalDateTime startedTime, completedTime;
}
