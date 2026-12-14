package com.example.bioplatform.research.collection.ewas.model;

import lombok.Data;
import java.time.LocalDateTime;

/** EWAS独立作业的持久化断点；与OpenLB、GSA及关联作业互不共用游标。 */
@Data
public class EwasCollectionJob {
    /** 作业ID，用于关联本轮唯一PMID队列。 */
    private Long id;
    /** RUNNING / STOPPED / FAILED / SUCCESS。 */
    private String status;
    /** LIST扫描两类列表；ENRICH补全队列；COMPLETE本轮已结束。 */
    private String phase;
    /** 0为普通文献，1为因果文献，2为两个列表都已扫描。 */
    private Integer datasetIndex;
    /** 当前列表已提交的记录偏移，不按请求页大小盲目递增。 */
    private Long nextOffset;
    /** 本轮固定分页大小。 */
    private Integer pageSize;
    /** 最近提交页的内容摘要，用于检测上游忽略offset重复返回同一页。 */
    private String lastPageHash;
    /** 已提交列表记录数，跨列表重复条目也计入扫描量。 */
    private Long rowsScanned;
    /** 没有合法PMID的列表条数；不猜补PMID或伪造资源。 */
    private Long rowsSkipped;
    /** 元数据处理尝试累计量，重试也计入；不同于去重文献总数。 */
    private Long metadataProcessed;
    /** 作业错误或失败项汇总。 */
    private String lastError;
    /** 作业初次开始时间。 */
    private LocalDateTime startedTime;
    /** 最近一次结束时间；恢复时清空。 */
    private LocalDateTime completedTime;
}
