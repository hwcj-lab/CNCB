# OMIX、GVM、BioSample 独立文献采集

调研与实现日期：2026-12-03。三个采集器独立于 OpenLB PMID 分流采集；查询 OpenLB 只是复用公共文献详情补全，不按 cncbBanks 是否为空筛选或再次分流。

## 已验证的官方入口

| 来源 | 列表读取方式 | 主文献口径 | 原库编号 |
|---|---|---|---|
| [OMIX 支持文章](https://ngdc.cncb.ac.cn/omix/statistics#articles) | 完整 HTML 中的 `papers-table`，不是分页文章 API | 页面 DOI 优先精确匹配项目出版信息；否则规范化标题精确匹配。多义匹配保留 UNMATCHED，不猜 PMID | OMIX267 等 |
| [GVM 全部提交](https://ngdc.cncb.ac.cn/gvm/submit/allsubmit) | 页面使用的 `/gvm/ajax/ajaxGetAllSubmission` JSON 接口 | 项目下全部出版文献为 GVM 主文献；来源原有 PMID 也保留 | GVM001658 等 |
| [BioSample 浏览](https://ngdc.cncb.ac.cn/biosample/browse/) | 建立会话后按 `pageNo/pageSize` 读取 HTML 的 `all_table` | 项目下全部出版文献为 BioSample 主文献。仅 NGDC/SAMC 表，不混入 INSDC 标签页 | SAMC5009338 等 |

GVM 实测参数：`pageNo=2&pageSize=2&sampleType=all&strategy=0&platform=0&sortField=accession&sortOrder=asc`，返回 GVM000012、GVM000013；`totalCount` 是字符串，不能按 JSON 数字类型限定。BioSample 实测 `pageNo=2&pageSize=50` 返回与第一页不同的样本；检查响应实际页号、总页数，防止服务端忽略分页参数。

项目读取复用现有 `BioProjectDocumentParser`：优先 [项目公开接口示例](https://ngdc.cncb.ac.cn/gwh/api/public/bioProject/PRJCA002715)，失败时回退该项目详情页的出版信息表。有效空出版数组就是没有出版信息。不存在额外按标题联网搜索 PMID 的流程。

OMIX267 对应 PRJCA002715 的页面文章匹配 PMID **33257699**；该项目另外两篇 35210398、41747244 不作为这一条 OMIX 文章的主文献。GVM、BioSample 按用户确认口径收录项目全部出版文献。

## 分层与数据流

```mermaid
flowchart TD
    O[OMIX HTML 文章表] --> F[来源工厂 NativeSourceFactory]
    G[GVM JSON 分页] --> F
    B[BioSample 会话 HTML 分页] --> F
    F --> R[原库线索队列 + 页游标]
    R --> P[BioProject 项目缓存 / 出版信息]
    P --> M{来源口径}
    M -->|OMIX| E[当前文章 DOI / 标题精确匹配]
    M -->|GVM / BioSample| A[项目全部出版文献]
    E --> Q[按文献身份去重的补全队列]
    A --> Q
    Q --> V[公共 PMID 元数据补全]
    V --> T[各自来源 publication 表]
    T --> I[既有文献整合同步]
    R --> X[文献与原库资源编号对应关系]
    T --> C[另行调用公共关联接口]
    C --> D[已知 BioProject 直接读取出版列表]
    D --> S[排除自己 / 单层去重 / 仅写当前数据库]
    T --> N[另行整理数据，再生成统计快照]
```

```text
research/collection/
├─ omix/service/OmixCollectionSource.java          # 只处理 OMIX 列表及固定列表文件
├─ gvm/service/GvmCollectionSource.java            # 只处理 GVM API
├─ biosample/service/BioSampleCollectionSource.java # 只处理 BioSample 页面与会话分页
├─ bioproject/service/relation/
│  └─ DirectBioProjectDiscoveryStrategy.java      # 新的已知项目优先关联策略
└─ common/nativecollection/
   ├─ controller/NativeCollectionController.java  # 三库共用控制面
   ├─ mapper/NativeCollectionMapper.java          # 只有签名；SQL 位于 XML
   ├─ model/                                     # 作业、线索、文献输入结构
   └─ service/
      ├─ NativeCollectionService.java             # 分页、暂停、续传和单项失败继续
      ├─ NativeSourceFactory.java                 # 白名单来源选择
      ├─ NativeCollectionHttp.java                # 会话、限速、超时及有限重试
      ├─ NativeProjectReader.java                 # 项目缓存与现有解析器复用
      ├─ NativePublicationMatcher.java            # 确定性匹配和业务身份键
      ├─ NativeRecordWriter.java                  # 线索解析结果与资源映射事务
      ├─ NativePublicationWriter.java             # 主文献合并、整合同步事务
      └─ NativeRelationIdentifierResolver.java    # PMID / DOI / sourceKey
```

作者、机构、基金、MeSH、关键词继续复用 `PublicationMetadataEnricher`、`PublicationMetadataProcessor`、`ResearchPublicationJsonMerger`、`GrantPayloads`。不把项目提交机构冒认为全部作者的署名机构。已有作者和基金按公共规则合并，空字段不能覆盖旧的有效内容。

## 先迁移，再部署

执行业务库脚本：`database/task2-native-sources-20261203.sql`。本次未在业务库执行迁移，也未启动全量业务采集。

实际业务库只读检查：`omix_publication`、`gvm_publication`、`biosample_publication` 已存在，公共采集所需基础字段齐全；本次新增三列尚不存在。因此部署新后端前必须执行迁移，否则整理/关联查询这些来源会提示缺列。

新增列：

| 列 | 用途 |
|---|---|
| `native_record_key` | 当前来源内稳定文献键：PMID 优先，其次 DOI，否则项目内标题摘要；唯一索引 |
| `native_accession` | 一条代表资源编号，方便原库追溯 |
| `bioproject_accession` | 已明确观察到的项目编号，多个逗号分隔，关联可直接使用 |

历史 PMID 行不强制回填，读取时仍可回退 `PMID:xxx`。PMID 列改为可空，以保留原库确实存在的 DOI/标题文献；不会凭空创造无文献资源为论文。

新增五张公共表按来源/作业共用，而非每库各建一套任务表：

| 表 | 用途 |
|---|---|
| `research_native_collection_job` | 来源、页游标、运行槽、扫描进度及整批状态 |
| `research_native_record_task` | 每条原库线索，保留原库编号；包括 EMPTY、UNMATCHED、FAILED 原因 |
| `research_native_project_cache` | 同一作业持久缓存项目出版列表和基金，多个样本不重复请求项目 |
| `research_native_paper_task` | 作业内按文献身份去重的补全队列、元数据缓存及失败原因 |
| `research_native_publication_resource` | 文献与全部原库编号的对应关系；避免百万 SAMC 编号反复塞入论文 JSON |

同一个来源内，同一个文献键只入一条补全队列。不同资源属于同一项目/论文时增加资源对应关系，不重复发起论文详情请求。跨来源同一论文分别保留各库归属，继续由原有整合/整理身份规则做总统计去重。没有 PMID 的记录不保证仅凭相似标题跨项目合并。

## 接口与调用顺序

`{source}` 使用小写 `omix`、`gvm`、`biosample`。默认端口 `http://127.0.0.1:8080`。

| 方法 | 地址 | 功能 |
|---|---|---|
| POST | `/api/collection/{source}/jobs/start` | 首次启动；PAUSED/STOPPED/FAILED 则继续原作业，并重试失败项 |
| GET | `/api/collection/{source}/status` | 当前来源状态、页游标、线索/文献状态计数 |
| POST | `/api/collection/{source}/jobs/stop` | 安全停止该来源，保留断点 |
| POST | `/api/collection/{source}/jobs/restart` | 新建完整扫描，不删除旧任务、已采集文献 |
| POST | `/api/collection/{source}/jobs/recover` | 确认旧进程退出后处理遗留 RUNNING；不自动采集 |
| GET | `/api/collection/{source}/publication-resources?key=PMID:33257699&page=1&size=50` | 分页查该文献全部原库编号 |

首次建议小批验证：

```json
{
  "pageSize": 50,
  "minDelayMs": 800,
  "maxAttempts": 3,
  "maxPages": 1
}
```

`maxPages=1` 是本次运行读取一页，处理完后 PAUSED，继续调用 start 读取后续页；`0` 为不限页数。续传沿用原作业冻结的 pageSize，修改它须 restart。三个来源互相独立，同一来源不允许两个 RUNNING 作业。进程退出后的 RUNNING 不自动抢占，避免多实例撞任务。

主采集完成后，**仍使用已有公共关联接口**，例如：

```http
POST /api/collection/publication-relations/jobs/start-pending-batch
Content-Type: application/json
```

```json
{
  "databaseCode": "OMIX",
  "batchSize": 100,
  "includeFailed": false,
  "maxPublications": 1000,
  "requestDelayMs": 800
}
```

换成 `GVM`、`BIOSAMPLE` 即选择对应数据库；不需要三个新的关联控制器。

单篇查看/重跑示例：

```json
{
  "databaseCode": "OMIX",
  "identifiers": {"pmid": "33257699"},
  "refreshPublication": false,
  "refreshRelations": true,
  "maxPublications": 100,
  "requestDelayMs": 800
}
```

提交 `/api/collection/publication-relations/jobs/start`。无 PMID 文献也可传 `doi` 或 `sourceKey`，例如 `{"sourceKey":"TITLE:实际摘要"}`。一个资源可对应多篇文章，所以资源编号不能作为文献唯一值直接替代；先查资源对应关系。

随后仍按已有接口执行：**关联采集 → 数据整理 → 快照生成**。主采集不会自动启动关联作业、整理或快照。新来源已接入既有来源适配器与增量读取，无需改快照计算方式。

## 关联策略规则

工厂优先级：三个新来源有明确项目号时选择 `BIOPROJECT_DIRECT`（50）；否则保留现有 cncbBanks（100）和原 BioProject 回退策略。Database Commons 不走新策略。

项目出版列表只读取一层，排除当前 PMID，同一项目重复出现的目标去重，多个已保存项目合并。目标 PMID 的详情复用既有关联写入流程，仅写当前作业数据库，不按目标 cncbBanks 二次分流。正常无出版文献视为空列表；网络失败保留错误，遵循公共作业单项失败后继续机制。

历史上只经 OpenLB 分流入库、尚未保存项目号的记录，会走原有回退路径。完成本来源独立采集后保存项目号，后续关联就优先直读项目，不必先查根文献的 cncbBanks。

## 断点、失败和数量说明

2026-12-04调整：GVM的Accession去除首尾空白后，只要求包含`GVM`（不区分大小写），允许字母和版本后缀；不含GVM的记录跳过并记后端日志，不因单条编号格式停止整页。来源URL对编号进行参数编码。

BioSample取得一页数据后，先按相同BioProject集合合并线索，再请求项目和文献详情。同组全部SAMC编号保留，在资源—文献关系表中分别保存。不同项目集合不合并；跨页或续传复用本作业持久项目缓存和去重文献队列，避免重复详情请求，同时保留新出现样本的对应关系。完整新扫描仍允许重新查询上游以取得更新，不永久跳过历史项目。

`rowsScanned`继续表示合并/过滤前实际读取的列表行数；BioSample的RECORD计数现在表示合并后的处理线索数，因此可能小于样本扫描量。PUBLICATION计数仍为作业内去重文献队列数。

页线索入队与 nextPage 同事务；线索解析生成文献队列、资源映射和完成状态同事务；主文献写入、整合同步与补全完成同事务。数据库异常回滚当前事务后停止，不会提前确认完成。

HTTP 连接超时 30 秒，请求超时 90 秒；可配置有限重试。项目或文献详情失败记录到任务 `last_error` 后继续其余项。列表页不可解析、分页未生效、数据库异常则保留游标并停止，避免静默漏页。完成全部队列后如仍有失败，整批状态 FAILED，start 重试失败项；成功项不从头重采。正常无文章 EMPTY、OMIX 无唯一匹配 UNMATCHED 不当成网络故障。

`rowsScanned` 是列表线索量；`recordsProcessed`、`publicationsProcessed` 是处理尝试量（含重试/更新），不能当新增论文数。`counts` 按 RECORD / PUBLICATION、状态分组，是当前作业去重后的队列计数，不是全业务库总量。

OMIX 每个作业保留一份固定解析列表文件。服务器迁移/恢复作业时需保留 `.local/native-collection`（可配置 `app.native-collection.cache-directory`）；缓存丢失后需 restart。GVM/BioSample 使用已提交页续传，但原站列表可能变动，新一轮完整扫描可补充变化；不承诺对外站持续更新列表提供数据库事务式快照。

BioSample 调研时约 234 万条 NGDC 资源，列表页数量远大于论文数。项目缓存减少详情请求，但完整扫描仍需逐页读取，不应按论文数量估算全量采集时间。没有出版文献的样本只保留采集线索，不作为本次文献主表的新论文。

## 验证范围

官方页面/API只读调研，固定响应节选写入解析测试。测试覆盖 OMIX 一对三匹配、GVM 字符串计数、BioSample 会话分页结果校验、项目全部出版文献口径、无 PMID 稳定键、资源对应关系去重、真实 Mapper XML、事务回滚、主文献根筛选、关联项目编号与排除自己。未进行百万级完整采集或业务库迁移压测。

验证结果：后端编译和 60 项测试通过，前端 4 项测试及生产构建通过；模块边界检查通过。真实页面调研和字段检查为只读操作，未执行迁移或业务采集。

前端入口：科研产出分析页面的“OMIX / GVM / BioSample 采集”按钮。面板仅提交参数、轮询进度，不在浏览器中解析项目、匹配文献或处理去重。默认每轮一页，确认效果后可按需设为不限页数。

可导入 Postman/Apipost：`docs/apipost/task2-native-sources-20261203.json`，共 26 个接口示例。按场景调用，不要整集合顺序运行（里面包含停止、恢复和新建扫描）。
