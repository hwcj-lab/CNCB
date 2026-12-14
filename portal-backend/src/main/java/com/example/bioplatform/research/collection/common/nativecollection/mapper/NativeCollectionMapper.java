package com.example.bioplatform.research.collection.common.nativecollection.mapper;

import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentWrite;
import com.example.bioplatform.research.collection.common.nativecollection.model.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;
import java.util.Map;

/** 公共任务层持久化；SQL统一位于NativeCollectionMapper.xml，来源表仅允许三个固定编码。 */
@Mapper
public interface NativeCollectionMapper {
    /** 指定来源最近任务及指定ID任务。 */
    NativeCollectionJob latest(String code);
    NativeCollectionJob job(long id);
    /** 创建、恢复及显式处理进程中断；不清空业务文献表。 */
    int create(NativeCollectionJob job);
    int resume(long id);
    int recover(String code);
    /** 重试失败记录和失败文献，成功项不重跑。 */
    int retryRecords(long jobId);
    int retryPapers(long jobId);
    int clearFailedProjects(long jobId);
    /** 页线索和页断点必须由同一个事务写入。 */
    int records(@Param("rows") List<NativeRecordTask> rows);
    int checkpoint(@Param("id") long id,@Param("next") long next,@Param("complete") boolean complete,@Param("hash") String hash,@Param("size") int size);
    /** 领取待解析线索，完成后保留状态与原因。 */
    List<NativeRecordTask> pendingRecords(@Param("jobId") long jobId,@Param("limit") int limit);
    int finishRecord(@Param("id") long id,@Param("status") String status,@Param("error") String error);
    int recordProgress(long id);
    /** 持久化项目缓存，避免百万样本对同一项目重复HTTP；失败缓存由resume清除。 */
    NativeProjectCache project(@Param("jobId") long jobId,@Param("accession") String accession);
    int saveProject(@Param("jobId") long jobId,@Param("accession") String accession,@Param("payload") String payload,@Param("error") String error);
    /** 相同作业内同一文献复用补全结果，新项目基金变化时只重新合并写入。 */
    NativePaperTask paper(@Param("jobId") long jobId,@Param("key") String key);
    int queuePaper(NativePaperTask paper);
    NativePaperTask nextPaper(long jobId);
    int finishPaper(@Param("id") long id,@Param("status") String status,@Param("metadata") String metadata,@Param("error") String error);
    int paperProgress(long id);
    /** 原库资源编号到文献的持久关系，不把海量SAMC编号重复塞进文献JSON。 */
    int resources(@Param("code") String code,@Param("key") String key,@Param("pmid") String pmid,@Param("accessions") List<String> accessions,@Param("projects") String projects);
    List<Map<String,Object>> publicationResources(@Param("code") String code,@Param("key") String key,@Param("offset") long offset,@Param("limit") int limit);
    /** 当前来源文献加锁合并；专用XML固定表名白名单。 */
    PublicationEnrichmentWrite lockPaper(@Param("code") String code,@Param("key") String key,@Param("pmid") String pmid);
    Map<String,Object> paperContext(@Param("code") String code,@Param("key") String key,@Param("pmid") String pmid);
    int writePaper(@Param("code") String code,@Param("key") String key,@Param("projects") String projects,@Param("accession") String accession,@Param("url") String url,@Param("row") PublicationEnrichmentWrite row);
    /** 状态计数与作业收尾。 */
    List<Map<String,Object>> counts(long jobId);
    long failures(long jobId);
    int finish(@Param("id") long id,@Param("status") String status,@Param("error") String error);
}
