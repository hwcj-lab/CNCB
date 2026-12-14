package com.example.bioplatform.research.collection.ewas.service.impl;

import com.example.bioplatform.common.BusinessException;
import com.example.bioplatform.research.collection.common.service.impl.PublicationMetadataEnricher;
import com.example.bioplatform.research.collection.ewas.dto.EwasCollectionStartRequest;
import com.example.bioplatform.research.collection.ewas.mapper.EwasCollectionMapper;
import com.example.bioplatform.research.collection.ewas.model.EwasCollectionJob;
import com.example.bioplatform.research.collection.ewas.model.EwasPublicationTask;
import com.example.bioplatform.research.collection.ewas.service.EwasCollectionService;
import com.example.bioplatform.research.common.PublicationValues;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** EWAS分页发现→PMID去重→公共元数据补全→本库主表写入；不运行任何关联发现。 */
@Service
@RequiredArgsConstructor
public class EwasCollectionServiceImpl implements EwasCollectionService {
    /** 持久化任务、列表队列和游标。 */
    private final EwasCollectionMapper mapper;
    /** 专用网络入口，内部复用公共元数据处理。 */
    private final EwasSourceClient source;
    /** 主表及任务完成的独立事务服务。 */
    private final EwasPublicationWriter writer;
    /** 原始列表及内容摘要序列化。 */
    private final ObjectMapper json;
    /** 页内任务与页游标的事务边界。 */
    private final TransactionTemplate transactions;
    /** 进程内互斥；数据库running_slot唯一键进一步防止多实例同时建立EWAS作业。 */
    private final AtomicBoolean running = new AtomicBoolean();
    /** 安全停止标记；不影响其他来源采集。 */
    private final AtomicBoolean stopRequested = new AtomicBoolean();
    /** 唯一后台线程，接口仅提交作业并立即返回。 */
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "ewas-collector");
        thread.setDaemon(true);
        return thread;
    });
    /** 当前阶段说明，只作为实时提示，恢复依据来自数据库。 */
    private volatile String message = "未启动";
    /** 当前正在处理的PMID；网络请求结束前可以通过status观察。 */
    private volatile String currentPmid;

    @Override
    public synchronized Map<String, Object> start(EwasCollectionStartRequest config, boolean restart) {
        if (!running.compareAndSet(false, true)) throw conflict("EWAS采集正在运行");
        try {
            EwasCollectionJob job = mapper.latest();
            if (job != null && "RUNNING".equals(job.getStatus()))
                throw conflict("存在RUNNING作业；确认旧进程已退出后先调用jobs/recover");
            if (!restart && job != null && Set.of("FAILED", "STOPPED").contains(job.getStatus())) {
                if (mapper.resume(job.getId()) != 1) throw conflict("EWAS作业状态已变化，请重新查询");
                mapper.retryFailed(job.getId());
            } else {
                job = new EwasCollectionJob();
                job.setPageSize(config.size());
                mapper.create(job);
            }
            long jobId = job.getId();
            stopRequested.set(false);
            message = "EWAS主文献采集已启动/恢复";
            executor.submit(() -> run(jobId, config));
            return status();
        } catch (RuntimeException e) {
            running.set(false);
            throw e;
        }
    }

    @Override
    public Map<String, Object> stop() {
        stopRequested.set(true);
        message = "已请求停止，等待当前网络请求或事务完成";
        return status();
    }

    @Override
    public Map<String, Object> status() {
        var result = new LinkedHashMap<String, Object>();
        var job = mapper.latest();
        result.put("running", running.get());
        result.put("stopRequested", stopRequested.get());
        result.put("message", message);
        result.put("currentPmid", currentPmid);
        result.put("job", job);
        result.put("taskCounts", job == null ? List.of() : mapper.counts(job.getId()));
        return result;
    }

    @Override
    public synchronized Map<String, Object> recover() {
        if (running.get()) throw conflict("当前进程EWAS采集正在运行，不能恢复");
        mapper.recover();
        message = "已恢复遗留作业状态；调用jobs/start可续传，不自动采集";
        return status();
    }

    /** 执行作业；页请求失败保留本页断点，单篇元数据失败落入FAILED队列后继续。 */
    void run(long jobId, EwasCollectionStartRequest config) {
        try {
            var job = mapper.job(jobId);
            while ("LIST".equals(job.getPhase())) {
                checkStop();
                message = "扫描EWAS " + dataset(job.getDatasetIndex()) + "，offset=" + job.getNextOffset();
                var page = source.page(job.getDatasetIndex(), job.getNextOffset(), job.getPageSize(), config,
                        stopRequested::get, value -> message = value);
                checkStop();
                importPage(job, page);
                job = mapper.job(jobId);
            }
            while (true) {
                checkStop();
                var task = mapper.next(jobId);
                if (task == null) break;
                currentPmid = task.getPmid();
                message = "补全EWAS主文献 PMID=" + currentPmid;
                com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentWrite row;
                try {
                    row = source.enrich(task, config, stopRequested::get, value -> message = value);
                    if ("EMPTY".equals(row.getStatus())) row.setError("OpenLB/PubMed未返回正文，保留EWAS页面文献信息");
                } catch (InterruptedException e) {
                    throw e;
                } catch (Exception e) {
                    row = PublicationMetadataEnricher.fromTask(EwasPublicationParser.toMetadataTask(task, json));
                    row.setStatus("FAILED");
                    row.setError(error(e));
                }
                checkStop();
                // 数据库错误不能按单篇上游失败吞掉：主表、整合和队列一同回滚，外层停止保留断点。
                writer.save(task, row);
            }
            long failed = mapper.failedCount(jobId);
            String summary = failed == 0 ? null : "EWAS队列已处理完，" + failed + "篇元数据补全失败；再次jobs/start仅重试失败项";
            mapper.finish(jobId, failed == 0 ? "SUCCESS" : "FAILED", summary);
            message = failed == 0 ? "EWAS主文献采集完成；未查询关联文献" : summary;
        } catch (InterruptedException e) {
            mapper.finish(jobId, "STOPPED", "采集停止；保留已提交列表和PMID断点");
            message = "EWAS采集已停止，可调用jobs/start继续";
        } catch (Exception e) {
            mapper.finish(jobId, "FAILED", error(e));
            message = "EWAS采集失败，已保留断点：" + error(e);
        } finally {
            currentPmid = null;
            running.set(false);
        }
    }

    /** 同一事务写入本页唯一PMID与下页位置；跨入口重复文献合并原文，不重复请求详情。 */
    private void importPage(EwasCollectionJob job, EwasSourceClient.Page page) {
        String pageHash = PublicationValues.sha(page.rows().toString());
        if (!page.rows().isEmpty() && pageHash.equals(job.getLastPageHash()))
            throw new IllegalStateException("EWAS重复返回同一页，不能确认offset生效；未推进游标");
        var pmids = new ArrayList<String>();
        for (JsonNode row : page.rows()) {
            String pmid = EwasPublicationParser.pmid(row);
            if (pmid != null) pmids.add(pmid);
        }
        transactions.executeWithoutResult(tx -> {
            var unique = new LinkedHashMap<String, EwasPublicationTask>();
            if (!pmids.isEmpty()) mapper.tasks(job.getId(), pmids.stream().distinct().toList()).forEach(task -> unique.put(task.getPmid(), task));
            int skipped = 0;
            try {
                for (JsonNode row : page.rows()) {
                    String pmid = EwasPublicationParser.pmid(row);
                    if (pmid == null) { skipped++; continue; }
                    var task = unique.computeIfAbsent(pmid, key -> {
                        var created = new EwasPublicationTask();
                        created.setJobId(job.getId());
                        created.setPmid(key);
                        return created;
                    });
                    task.setSeedJson(EwasPublicationParser.mergeSeed(task.getSeedJson(), dataset(job.getDatasetIndex()), row, json));
                }
            } catch (Exception e) {
                throw new IllegalStateException("EWAS列表原文合并失败", e);
            }
            if (!unique.isEmpty()) mapper.queue(new ArrayList<>(unique.values()));
            long next = job.getNextOffset() + page.rows().size();
            boolean complete = next >= page.total();
            mapper.checkpoint(job.getId(), complete ? job.getDatasetIndex() + 1 : job.getDatasetIndex(),
                    complete ? 0 : next, complete ? null : pageHash, page.rows().size(), skipped);
        });
    }

    /** 两个固定入口的原文键，顺序不能随显示名称变化。 */
    private static String dataset(int index) { return index == 0 ? "association" : "causation"; }

    /** 每个请求及写库边界检查停止，避免推进尚未处理的游标。 */
    private void checkStop() throws InterruptedException {
        if (stopRequested.get() || Thread.currentThread().isInterrupted()) throw new InterruptedException("采集停止");
    }

    /** 限制错误长度以适配现有VARCHAR字段，不输出数据库凭据。 */
    private static String error(Exception error) {
        String value = error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
        return value.substring(0, Math.min(1800, value.length()));
    }

    /** 单进程互斥或遗留任务状态冲突。 */
    private static BusinessException conflict(String message) {
        return new BusinessException(HttpStatus.CONFLICT, "EWAS_JOB_CONFLICT", message);
    }

    /** 只结束当前EWAS线程，不更改其他来源任务状态。 */
    @PreDestroy
    void close() {
        stopRequested.set(true);
        executor.shutdownNow();
    }
}
