package com.example.bioplatform.research.collection.ewas.mapper;

import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentWrite;
import com.example.bioplatform.research.collection.ewas.model.EwasCollectionJob;
import com.example.bioplatform.research.collection.ewas.model.EwasPublicationTask;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

/** EWAS任务与主表持久层；所有SQL定义在EwasCollectionMapper.xml，表名固定。 */
@Mapper
public interface EwasCollectionMapper {
    /** 查询最近作业，供启动恢复和状态展示。 */
    EwasCollectionJob latest();
    /** 按固定作业ID查询，避免运行期间误读其他作业。 */
    EwasCollectionJob job(long id);
    /** 创建LIST作业，由XML回填生成主键。 */
    int create(EwasCollectionJob job);
    /** 将停止或失败作业恢复到RUNNING；完整结束的作业需新扫描。 */
    int resume(long id);
    /** 显式恢复进程退出遗留的RUNNING状态，不改变列表游标。 */
    int recover();
    /** 同一作业失败项重置待处理；成功和EMPTY不重跑。 */
    int retryFailed(long jobId);
    /** 查询本页PMID对应的已存列表原文，合并两个入口重复记录。 */
    List<EwasPublicationTask> tasks(@Param("jobId") long jobId, @Param("pmids") List<String> pmids);
    /** 一页唯一PMID任务批量写入；与checkpoint同事务提交。 */
    int queue(@Param("rows") List<EwasPublicationTask> rows);
    /** 保存已提交页的来源下标、实际偏移、页摘要和计数。 */
    int checkpoint(@Param("id") long id, @Param("dataset") int dataset, @Param("offset") long offset,
                   @Param("hash") String hash, @Param("scanned") int scanned, @Param("skipped") int skipped);
    /** 领取本作业一个PENDING任务，失败任务留到下一次start恢复。 */
    EwasPublicationTask next(long jobId);
    /** 原始表旧JSON加行锁，避免补全覆盖并发关联流程刚更新的有效信息。 */
    PublicationEnrichmentWrite lockPublication(String pmid);
    /** 写EWAS主记录，直接设置is_primary=1；不根据cncbBanks分流，不写关联边。 */
    int writePublication(PublicationEnrichmentWrite row);
    /** 完成当前PMID队列项并保存错误，连同主表写入一起提交。 */
    int finishTask(@Param("id") long id, @Param("status") String status, @Param("error") String error);
    /** 累计本作业已提交的元数据处理尝试。 */
    int progress(long id);
    /** 返回本作业的唯一PMID状态计数，不把扫描重复条数当入库文献数。 */
    List<Map<String, Object>> counts(long jobId);
    /** 判断是否仍有失败PMID，决定最终作业状态。 */
    long failedCount(long jobId);
    /** 写入本轮结束状态及说明。 */
    int finish(@Param("id") long id, @Param("status") String status, @Param("error") String error);
}
