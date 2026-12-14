package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.common.BusinessException;
import com.example.bioplatform.research.collection.bioproject.service.impl.BioProjectRelatedResourceResolver;
import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentTask;
import com.example.bioplatform.research.collection.common.dto.PublicationEnrichmentWrite;
import com.example.bioplatform.research.collection.common.nativecollection.mapper.NativeCollectionMapper;
import com.example.bioplatform.research.collection.common.nativecollection.model.*;
import com.example.bioplatform.research.collection.common.service.impl.PublicationMetadataEnricher;
import com.example.bioplatform.research.common.PublicationValues;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** 三个来源的公共任务编排：分页持久化→项目匹配→文献去重补全；来源解析由工厂分派。 */
@Service
@RequiredArgsConstructor
public class NativeCollectionService {
    private final NativeSourceFactory sources;
    private final NativeCollectionMapper mapper;
    private final NativeProjectReader projects;
    private final NativeRecordWriter recordWriter;
    private final NativePublicationWriter paperWriter;
    private final BioProjectRelatedResourceResolver projectResolver;
    private final ObjectMapper json;
    private final TransactionTemplate transactions;
    /** 缓存目录由服务端配置，文件名由来源白名单和UUID生成。 */
    @Value("${app.native-collection.cache-directory:.local/native-collection}")
    private String cacheDirectory;
    /** 三个来源可分别执行，但同一来源仅一个运行作业。 */
    private final Map<String,State> states=new ConcurrentHashMap<>();
    private final ExecutorService executor=Executors.newFixedThreadPool(3,r->{var t=new Thread(r,"native-source-collector");t.setDaemon(true);return t;});

    /** 开始/续传所选来源；restart只新建扫描，不删除历史文献和资源对应关系。 */
    public synchronized Map<String,Object> start(String requested,NativeCollectionRequest request,boolean restart) {
        String code=sources.require(requested).code();State state=state(code);
        if(!state.running.compareAndSet(false,true)) throw conflict("该来源采集正在运行");
        try {
            NativeCollectionJob job=mapper.latest(code);
            if(job!=null&&"RUNNING".equals(job.getStatus())) throw conflict("存在RUNNING任务；确认旧进程退出后先recover");
            if(!restart&&job!=null&&Set.of("PAUSED","STOPPED","FAILED").contains(job.getStatus())) {
                if(mapper.resume(job.getId())!=1) throw conflict("作业状态已变化");
                mapper.retryRecords(job.getId());mapper.retryPapers(job.getId());mapper.clearFailedProjects(job.getId());
            } else {
                job=new NativeCollectionJob();job.setSourceCode(code);job.setPageSize(request.size());
                job.setCacheFile(Path.of(cacheDirectory).toAbsolutePath().normalize().resolve(code.toLowerCase(Locale.ROOT)+"-"+UUID.randomUUID()+".json").toString());
                mapper.create(job);
            }
            long id=job.getId();state.stop.set(false);state.message="采集启动/恢复中";
            executor.submit(()->run(id,request));return status(code);
        } catch(RuntimeException e) { state.running.set(false);throw e; }
    }

    /** 查询独立来源的实时说明、已提交游标和线索/文献状态计数。 */
    public Map<String,Object> status(String requested) {
        String code=sources.require(requested).code();State state=state(code);var job=mapper.latest(code);
        var result=new LinkedHashMap<String,Object>();result.put("running",state.running.get());result.put("stopRequested",state.stop.get());
        result.put("message",state.message);result.put("currentRecord",state.current);result.put("job",job);
        result.put("counts",job==null?List.of():mapper.counts(job.getId()));return result;
    }
    /** 只停止所选来源，当前请求/事务边界保留断点。 */
    public Map<String,Object> stop(String code) { state(sources.require(code).code()).stop.set(true);return status(code); }
    /** 显式恢复进程退出遗留状态，不自动发起采集。 */
    public synchronized Map<String,Object> recover(String requested) {
        String code=sources.require(requested).code();if(state(code).running.get()) throw conflict("当前来源仍在运行");
        mapper.recover(code);return status(code);
    }
    /** 分页查看原库资源编号与文献的关系，不一次返回海量样本清单。 */
    public List<Map<String,Object>> resources(String code,String key,int page,int size) {
        return mapper.publicationResources(sources.require(code).code(),key,(long)(page-1)*size,size);
    }

    /** 每页及时处理并产生结果，无需等BioSample全部百万级样本扫描结束才写第一篇文献。 */
    void run(long id,NativeCollectionRequest config) {
        var job=mapper.job(id);String code=job.getSourceCode();var state=state(code);
        var http=new NativeCollectionHttp(config.delay(),config.attempts(),state.stop::get);
        var metadata=new PublicationMetadataEnricher(http.metadataTransport(),json,projectResolver);
        var projectCache=new LinkedHashMap<String,JsonNode>();
        int pages=0;
        try {
            while(true) {
                check(state);
                resolveRecords(job,http,projectCache,state);
                enrich(job,metadata,state,config);
                job=mapper.job(id);
                if(Boolean.TRUE.equals(job.getListComplete())) break;
                if(config.pages()>0&&pages>=config.pages()) {
                    mapper.finish(id,"PAUSED","达到本次maxPages预算，start可继续下一页");return;
                }
                state.message="读取"+code+"第"+job.getNextPage()+"页";
                var page=sources.require(code).read(job.getNextPage(),job.getPageSize(),Path.of(job.getCacheFile()),http);
                check(state);importPage(job,page);pages++;
                job=mapper.job(id);
            }
            long failed=mapper.failures(id);
            mapper.finish(id,failed==0?"SUCCESS":"FAILED",failed==0?null:failed+"条失败已记录；start可重试失败项");
            state.message=failed==0?"扫描及补全完成；无出版信息/未匹配记录详见counts":failed+"条失败，其余队列已处理";
        } catch(InterruptedException e) {
            mapper.finish(id,"STOPPED","停止采集，保留已提交页及队列断点");state.message="已停止，可start续传";
        } catch(Exception e) {
            mapper.finish(id,"FAILED",error(e));state.message="列表/数据库处理失败，保留断点："+error(e);
        } finally { state.current=null;state.running.set(false); }
    }

    /** 页入队与下页位置同事务提交；重复返回同一页时拒绝推进。 */
    private void importPage(NativeCollectionJob job,NativeCollectionSource.Page page) throws Exception {
        String hash=PublicationValues.sha(json.writeValueAsString(page.records()));
        if(!page.records().isEmpty()&&hash.equals(job.getLastPageHash())) throw new IllegalStateException("上游重复返回同一页，未推进游标");
        var tasks=new ArrayList<NativeRecordTask>();
        for(var seed:page.records()) { var task=new NativeRecordTask();task.setJobId(job.getId());task.setRecordHash(PublicationValues.sha(seed.key()));task.setSeedJson(json.writeValueAsString(seed));tasks.add(task); }
        transactions.executeWithoutResult(tx->{if(!tasks.isEmpty())mapper.records(tasks);mapper.checkpoint(job.getId(),job.getNextPage()+1,page.complete(),hash,page.scannedRows());});
    }

    /** 每个资源读取已缓存项目；不同资源的出版物通过文献队列唯一键合并。 */
    private void resolveRecords(NativeCollectionJob job,NativeCollectionHttp http,Map<String,JsonNode> cache,State state) throws Exception {
        while(true) {
            var batch=mapper.pendingRecords(job.getId(),100);if(batch.isEmpty())return;
            for(var task:batch) {
                check(state);var seed=json.readValue(task.getSeedJson(),NativeCollectionSeed.class);state.current=seed.key();
                var found=new LinkedHashMap<String,NativeResolvedPaper>();String failure=null;
                if(seed.pmid()!=null) {
                    var paper=json.createObjectNode().put("pubmedId",seed.pmid()).put("articleTitle",seed.title()).put("doi",seed.doi());
                    found.put("PMID:"+seed.pmid()+":",new NativeResolvedPaper("PMID:"+seed.pmid(),"",paper,json.createArrayNode()));
                }
                for(String accession:seed.projects()) {
                    check(state);state.message="读取/复用BioProject "+accession;
                    try {
                        JsonNode project=cache.get(accession);
                        if(project==null) {project=projects.read(job.getId(),accession,http);cache.put(accession,project);if(cache.size()>512)cache.remove(cache.keySet().iterator().next());}
                        for(var paper:NativePublicationMatcher.select(seed,project)) {
                            String key=NativePublicationMatcher.key(paper,accession);
                            found.putIfAbsent(key+":"+accession,new NativeResolvedPaper(key,accession,paper,project.path("listGrants")));
                        }
                    } catch(InterruptedException e) {throw e;}
                    catch(Exception e) {
                        if(persistence(e))throw e;
                        failure=error(e);
                    }
                }
                String status=failure!=null?"FAILED":!found.isEmpty()?"SUCCESS":seed.matchArticle()?"UNMATCHED":"EMPTY";
                String explanation=failure!=null?failure:found.isEmpty()?(seed.matchArticle()?"项目出版列表未唯一匹配页面DOI/标题；未猜补PMID":"资源无项目编号或项目暂无出版信息"):null;
                check(state);
                recordWriter.save(job.getSourceCode(),task,seed,List.copyOf(found.values()),status,explanation);
            }
        }
    }

    /** 元数据错误保存失败后继续下一篇；数据库写入错误由外层停止并回滚当前文献。 */
    private void enrich(NativeCollectionJob job,PublicationMetadataEnricher metadata,State state,NativeCollectionRequest config) throws Exception {
        while(true) {
            check(state);var task=mapper.nextPaper(job.getId());if(task==null)return;state.current=task.getPublicationKey();
            var seed=json.readTree(task.getSeedJson());PublicationEnrichmentTask input=input(task,seed);
            PublicationEnrichmentWrite result;String cache=null;
            try {
                result=task.getMetadataJson()==null?metadata.enrich(input,config.attempts(),state.stop::get,value->state.message=value)
                        :json.readValue(task.getMetadataJson(),PublicationEnrichmentWrite.class);
                if("EMPTY".equals(result.getStatus()))result.setError("未返回文献详情，保留原库已确认出版信息");
                cache=json.writeValueAsString(result);
            } catch(InterruptedException e) {throw e;}
            catch(Exception e) { result=PublicationMetadataEnricher.fromTask(input);result.setStatus("FAILED");result.setError(error(e)); }
            check(state);paperWriter.save(job.getSourceCode(),task,result,cache);
        }
    }

    /** 已明确无PMID的出版记录保留DOI/标题，不触发反向PMID搜索或额外项目关联查询。 */
    private PublicationEnrichmentTask input(NativePaperTask task,JsonNode seed) {
        var input=new PublicationEnrichmentTask();input.setId(task.getId());input.setRecordKey(task.getPublicationKey());
        input.setPmid(seed.path("pmid").asText(null));input.setDoi(seed.path("doi").asText(null));input.setTitle(seed.path("title").asText(null));
        input.setJournalTitle(seed.path("journalTitle").asText(null));if(seed.hasNonNull("pubYear"))input.setPubYear(seed.path("pubYear").asInt());
        input.setGrantsJson(seed.path("grants").isArray()?seed.path("grants").toString():"[]");
        input.setAuthorsJson("[]");input.setCncbBanksJson("[]");input.setMeshHeadingsJson("[]");return input;
    }
    private State state(String code) {return states.computeIfAbsent(code,key->new State());}
    private static void check(State state)throws InterruptedException {if(state.stop.get()||Thread.currentThread().isInterrupted())throw new InterruptedException("停止采集");}
    private static boolean persistence(Throwable e) {for(Throwable c=e;c!=null;c=c.getCause())if(c instanceof org.springframework.dao.DataAccessException||c instanceof java.sql.SQLException)return true;return false;}
    private static String error(Exception e) {String value=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();return value.substring(0,Math.min(1800,value.length()));}
    private static BusinessException conflict(String message) {return new BusinessException(HttpStatus.CONFLICT,"NATIVE_JOB_CONFLICT",message);}
    /** 单来源运行时状态；所有可恢复依据仍在数据库。 */
    private static class State {final AtomicBoolean running=new AtomicBoolean(),stop=new AtomicBoolean();volatile String message="未启动",current;}
    @PreDestroy void close() {states.values().forEach(state->state.stop.set(true));executor.shutdownNow();}
}
