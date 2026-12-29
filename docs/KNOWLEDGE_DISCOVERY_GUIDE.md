# 知识发现与年度趋势（2026-12-14）

新增入口为 `/knowledge-discovery`。后端集中在 `com.example.bioplatform.knowledge`，前端集中在 `src/modules/knowledge`，SQL集中在 `mapper/knowledge`。原资源推荐和科研统计入口保留；既有采集、整理任务不会因打开页面而自动运行。

## 安装及兼容

已有MySQL库先执行 `database/task2-knowledge-discovery-20261214.sql`，再启动新版后端。脚本只给 `research_stat_snapshot` 新增两个带中文注释的字段，不删除数据，不重建已有快照：

| 字段 | 用途 |
|---|---|
| record_mode | 冻结快照对象范围，旧值NULL仍按include_resources解释 |
| patent_count | 明确标记为专利的计数，默认0 |

新建库的基础 `database/schema.sql` 已包含这两个字段。H2演示与测试读取该基础结构。迁移脚本不自动执行，避免应用启动时修改业务表。

本次已在当前本机 `bio_portal` 执行该增量迁移，并核验原字段及索引不变。其他部署环境仍需执行脚本。升级前快照表结构保存在本地 `.local/mysql-validation/knowledge-snapshot-schema-before-20261214.sql`，未启动业务采集、整理或快照任务。

创建快照新增可选 `recordMode`：

| 值 | 范围 |
|---|---|
| PAPER | 仅论文（现有PUBLICATION记录） |
| RESOURCE | 仅科研数据成果（现有RESOURCE记录） |
| PAPER_RESOURCE | 论文＋科研数据成果，兼容旧includeResources=true |
| PATENT | 仅专利 |
| ALL | 上述三类 |

旧请求仍可只发送 `includeResources`，旧快照不用重新生成。结果中的 `literatureCount`、`resourceCount`、`patentCount` 分别返回类型分项，历史兼容字段 `publicationCount/recordCount` 表示当前口径的统计对象总数。

对象类型对外编码为1论文、2科研数据成果、3专利。RESOURCE仍是原流程定义的无原生文献资源，并不意味着所有生物样本都是经认定的科技成果，验收应选择认可的真实数据集样本。PATENT只有来源适配器明确标记时才收录，不能根据缺少PMID、标题或资源类型推测。当前没有真实专利来源，专利列表和专利快照为空是预期行为，不代表已经通过真实专利检索验收。

## 搜索、筛选与导航

`GET /api/knowledge/search`查询指定成功快照中的科研成果元数据，不混入数据库或工具目录；目录服务保留在原有独立接口中。

| 参数 | 含义 |
|---|---|
| snapshotId | 科研结果使用的成功快照，省略取最新成功版本 |
| query | 名称、论文标题、PMID/DOI、资源编号、作者/机构/资助方/主题等关键词 |
| target | ALL、PAPER、RESOURCE或PATENT |
| dataType | 数据类型编码，例如DNA，来自当前目录标签 |
| discipline | 学科/主题编码，来源范围由快照冻结的分类配置决定 |
| scope | TOTAL或快照包含的数据库编码 |
| fromYear/toYear | 成果发表/发布年份区间，含边界 |
| sort | RELEVANCE、NAME、YEAR；对象搜索另外支持COUNT |
| page/size | 页码和每页数量，size最多100 |

类型、学科可以组合筛选。学科是已确认的数据库主题归类，不是额外推断论文的学科。类型分面忽略当前类型选择，学科分面忽略当前学科选择，其余条件保持一致。多标签结果可能计入多个分类，分类计数不保证相加等于总数。

词表位于 `src/main/resources/knowledge/aliases.json`。显式名称/别名映射会返回 `expandedTerms`，支持维护后重新部署；不声称是自动本体推理。匹配人员、机构、资助方时，对象卡片位于成果列表前，对象内按精确匹配、产出量和名称排序。百分号、下划线按字面检索，不作为用户提供的SQL通配符。

没有成功科研快照时，成果列表为空，页面明确说明状态；无效的显式快照ID不会悄悄切换到其他版本。

## 对象与年度趋势

- `GET /api/knowledge/entities/{type}`：搜索完整整理成员，type为AUTHOR、INSTITUTION、FUND，不依赖首页前50维度结果。
- `GET /api/knowledge/entities/{type}/{key}/trend`：按同一成员键查询年度去重产出量。
- `GET /api/knowledge/entities/{type}/{key}/records`：查询对象全部成果，或用fromYear=toYear查看单年度。
- `GET /api/knowledge/records/{id}`：返回成果元数据和实际来源业务键，关联导航使用对应来源键，不把跨库桥接PMID误当作每个来源都具有的PMID。

每个查询固定到快照的整理修订，沿用来源、是否包含关联记录、对象类型及规范文献身份去重规则。同篇跨来源的年份冲突取有效记录中的最早年份，不重复计入不同年度。显式年份区间中的零产出年补0，未知年份另列，不把未入前50榜单当作0。

AUTHOR是姓名＋署名机构组合，不是已验证的跨机构自然人身份。FUND目前是资助方口径，不是按具体基金项目编号统计。“年度去重产出量”可作为变化趋势指标，不代表H指数、引用影响或综合科研能力评分。

## 四类服务契约

`GET /api/knowledge/contracts`返回数据库、成果实体、工具信息及集成检索四类服务的实际地址、方法、参数和能力边界。OpenAPI说明仍由Swagger提供，前端可通过 `VITE_OPENAPI_URL` 配置其外部地址。

工具服务复用 `/api/tools/{id}` 的信息与官方入口查询，不承诺提交数据执行远程算法。关联文献复用既有 `/api/collection/publication-relations/publications`，读取当前关联边；成果统计和趋势固定历史修订，两者的时间口径不同。未采集的关联关系显示为空，不制造关联数据。

## 验证及测试边界

`KnowledgeIntegrationTest`使用隔离H2数据验证：论文/成果/专利范围、旧混合口径兼容、DOI桥接、跨来源去重、版本有效区间、年份冲突、前50之外对象检索、零产出年、分页和参数错误。测试专利样本只存在于隔离测试库，不写入业务来源。

知识发现已删除数据库/工具目录UNION分支，不修改任何原表字符集。真实MySQL只读兼容性检查使用不存在的来源和修订0，验证SQL可执行；它不能代替真实业务样本对账或全库性能验收。浏览器交互验证采用模拟API数据，与后端隔离集成测试分开进行。

这次新增能力可用于原自测步骤的联合检索、显式词表扩展、分面排序、对象优先展示及人员/机构年度趋势。真实专利数据接入、按项目编号统计基金、跨机构自然人身份关联、远程工具计算执行和大数据性能验收仍需各自的真实样本及契约，不应把占位类型或目录查询宣称为这些能力已通过验收。
# 统一发现页面的数据口径与筛选

详情字段、Unicode空白归一、来源列和标准分页的最新说明见[详情与分页说明](KNOWLEDGE_DETAIL_AND_PAGINATION.md)。

## 作者搜索：姓名与署名机构分开输入

“对象搜索与年度趋势”选择“作者＋机构”后，填写作者姓名和可选的署名机构。默认勾选“精确姓名”，例如 `Xia Li`＋`Harbin Medical University`；机构可以只填 `Harbin`。两个条件必须匹配同一作者署名行，不能把其他合作者的机构配给此作者。机构留空会返回该姓名在不同机构的候选对象；取消精确姓名后支持姓名片段包含匹配，但大范围模糊搜索会更慢。

接口：`GET /api/knowledge/entities/AUTHOR?snapshotId=2&scope=TOTAL&authorName=Xia%20Li&institutionName=Harbin&authorMatch=EXACT&sort=COUNT&page=1&size=20`。`authorMatch`支持`EXACT`（默认）和`CONTAINS`；新条件仅用于AUTHOR对象搜索。原`query`参数继续支持旧的显示名称包含检索。选定对象后，年度趋势和成果穿透仍使用其64位成员key，不把姓名当作唯一身份。

优化：有文本条件时先筛选并物化命中成员，再关联固定修订的论文做完整去重聚合，最后排序分页，不用“先取前N个作者”代替全局统计。MySQL精确姓名使用`ix_prepared_author_name(author_name)`索引；数据库字段采用现有大小写不敏感排序规则。当前数据库已在线安装索引，其他已有环境需执行[索引增量脚本](../database/task2-author-search-index-20261214.sql)。新环境建表脚本已包含该索引，不必重新整理或生成快照。

2026-12-14本机MySQL只读复测：快照2、全部12个来源、仅论文，旧`query=Xia Li`查询在约16秒时超时；新精确姓名＋机构的原生JDBC SQL六次样本范围内耗时2–84ms（其中三次为仅姓名），Mapper另测413ms/7ms，未使用MyBatis同会话结果缓存。执行计划的姓名候选估计从约233458行缩小至78行；Harbin候选仍为46篇。以上是SQL/Mapper样本，不是端到端HTTP性能承诺，未验证所有姓名、并发、空条件浏览或宽泛包含检索的性能。

统一发现仅检索所选成功快照对应整理修订的论文、科研数据成果和专利。数据库和工具目录不作为结果类型、不参与计数；由资源推荐页面及独立服务接口提供。

数据来源：

| 内容 | 读取位置 |
| --- | --- |
| 来源数据库类型映射（不作为结果） | `database_resource` |
| 论文/成果标题、年份、来源 | `research_prepared_document`，按`research_prepared_snapshot.preparation_revision`读取有效版本 |
| 跨来源DOI/PMID身份桥接 | `research_prepared_identity`，使用同一整理修订 |
| 作者、机构、基金、主题名称检索 | 对应`research_prepared_author/institution/fund/topic`成员表 |
| 来源数据库数据类型 | `data_type`、`database_data_type`及数据库目录 |
| 来源数据库主题分类 | 所选快照`research_prepared_snapshot.topic_scopes_json`冻结的主题到来源代码映射 |

数据类型通过目录中的数据库类型关系选出来源；科研来源与目录按来源代码/名称规范化后匹配，不是论文自身的类型标注，也不是论文到数据库目录的直接外键。主题通过冻结的来源代码集合筛选，不代表对论文题目/摘要做了自动学科识别。

例如，若GSA在目录中登记为DNA类型，并在快照主题中归入“序列”，选择DNA或“序列”会纳入GSA来源中符合当前范围的论文；并不证明每篇论文的研究主题都是DNA或序列。

`P:数字`是按PMID形成的去重记录标识。列表正常显示标题；缺标题时显示“论文标题缺失”，标识放在下一行。跨来源合并时忽略空白标题，避免空串覆盖有效标题。无关键词时没有相关度可计算，默认有标题优先；有关键词时当前规则为精确名称/标题匹配优先，其余按名称排序，不是全文相关度评分。

类型/主题按钮再次点击可以取消，也可以点“全部类型”“全部主题”。“重置筛选”清除关键词、来源、类型、主题、年份、排序和对象选择，保留所选快照。起始和结束年份使用可清空的年份选择器，按发表/发布年份筛选；选择后点击“应用筛选”，开始晚于结束时显示错误并不发请求。

