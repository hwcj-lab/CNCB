# 三个测试用例：接口、页面及真实截图对照

日期：2026-12-14。本次启动当前工作区前后端，连接现有MySQL，只进行读取；没有启动采集、整理、生成或删除快照。截图没有使用模拟接口或替换页面数据。

前端：http://127.0.0.1:5173；后端：http://127.0.0.1:8080。下表API路径均加后端地址。对应系统侧栏“资源与工具推荐”“科研产出分析”“知识发现与年度趋势”。

**实际结论：不能认定全部测试已通过。** 原有科研统计五维图表成功展示，数据库和工具接口成功返回；新增知识发现页面在本轮多次出现15秒请求超时，后端还记录了MySQL连接读取超时。串行复核已成功展示统一发现、论文来源详情，以及限定BioSample范围的真实人员/机构年度趋势。根因仍需进一步定位，不能断言只是前端或SQL问题；局部成功也不代表全范围稳定。

成功快照2绑定整理修订2，论文18144篇（有年份18068篇），资源0，专利0；快照1同样仅论文。详见[snapshots.json](snapshots.json)、[options.json](options.json)。[真实请求响应记录](requests.json)、[成功空词搜索](empty-search.json)、[真实作者对象](authors.json)。这些为现有业务数据，不是独立预期基准。

## 新功能是否需要重新生成快照

| 情况 | 是否需要 | 操作 |
| --- | --- | --- |
| 旧快照增加统一发现、完整对象搜索、年度趋势页面 | 不需要 | 选择原成功快照，按它冻结的整理修订读取完整成员 |
| 演示仅资源、论文＋资源、仅专利或全部类型的新统计口径 | 需要新的对应范围快照 | 在科研产出分析点击“生成新快照”，选择类型；保留旧快照 |
| 整理表已存在的资源，生成包含资源的统计 | 通常只需新快照 | 先确认当前整理版本包含RESOURCE；不必为界面升级重新整理 |
| 采集新增、原始文献修正、新来源或专利来源接入 | 需要先整理，再生成快照 | 旧快照继续保留旧版本数据 |
| 尚无真实专利来源，仅创建专利快照 | 不能完成专利测试 | 空快照不能代替专利命中、统计和导航验证 |

资源是当前整理模型中的科研数据成果口径，并非任意非论文记录均可自动认定为正式科技成果；需与测试样本定义一致。

## 逐步骤对应

| 测试步骤 | 测试内容 | 接口（GET） | 页面位置 | 本次结果/限制 | 截图 |
| --- | --- | --- | --- | --- | --- |
| 6.2.1.2.1 步骤1 | 主名称、别名、扩展词、跨资源来源 | /api/knowledge/search?snapshotId=2&query=GSA；query=Genome%20Sequence%20Archive | /knowledge-discovery → 统一发现 | 已实现入口和词表扩展；本轮页面超时，尚未取得两次成功命中对照。 | [004-1a](004-1a.png)、[004-1b](004-1b.png) |
| 6.2.1.2.1 步骤2 | 资源类型、学科筛选和分面计数 | /api/knowledge/options?snapshotId=2；/api/knowledge/search?snapshotId=2&target=PAPER&discipline=PROJECT | /knowledge-discovery → 统一发现，上方筛选/分面按钮 | 串行复核成功展示全范围18641条（论文18144、数据库118、工具379）及分面，并取得BioSample来源筛选结果。最初筛选截图有超时，尚需完整核对类型＋学科筛选前后预期集合。 | [004-2a](004-2a.png)、[004-2a-recheck](004-2a-recheck.png)、[004-2b](004-2b.png)、[004-2-scoped](004-2-scoped.png) |
| 6.2.1.2.1 步骤3 | 学科导航与排序 | /api/knowledge/search?snapshotId=2&discipline=PROJECT&sort=NAME | /knowledge-discovery → 分类按钮、名称/年份排序 | 排序控件存在；本轮未成功记录排序前后命中序列。分类为冻结的数据库主题标签，并非任意论文的学科自动分类。 | [004-3](004-3.png) |
| 6.2.1.2.1 步骤4 | 人员、机构、基金核心实体优先展示 | /api/knowledge/search?snapshotId=2&query=Xia%20Li；/api/knowledge/entities/AUTHOR?snapshotId=2&size=1；INSTITUTION/FUND同路径 | /knowledge-discovery → 统一发现优先卡片；对象搜索与年度趋势 | 全范围核心实体优先检索超时；限定BioSample后完整对象列表搜索成功，人员和机构趋势可进入。对象列表成功不等于人员/机构/基金三类优先卡片规则全部通过。FUND为资助方，不是项目编号。 | [004-4](004-4.png)、[004-4-AUTHOR-scoped](004-4-AUTHOR-scoped.png)、[004-4-INSTITUTION-scoped](004-4-INSTITUTION-scoped.png)、[004-4-FUND-scoped](004-4-FUND-scoped.png) |
| 6.2.1.2.2 步骤1 | 论文、专利、科技成果三类检索 | /api/knowledge/search?snapshotId=2&target=PAPER；target=RESOURCE；target=PATENT | /knowledge-discovery → 统一发现 → 结果类型 | 现有快照1、2均为PAPER。论文有18144篇；资源需新建包含资源的快照；专利尚无来源。类型入口存在不等于三类真实样本均通过。 | [005-1-PAPER](005-1-PAPER.png)、[005-1-RESOURCE](005-1-RESOURCE.png)、[005-1-PATENT](005-1-PATENT.png) |
| 6.2.1.2.2 步骤2 | 命中详情、来源与关联跳转 | /api/knowledge/records/P%3A36057605?snapshotId=2；/api/collection/publication-relations/publications?databaseCode=BIOPROJECT&identifierType=PMID&identifier=36057605&page=1&size=100 | /knowledge-discovery → 命中标题/详情与关联导航 → 查询关联文献 | 串行复核成功进入真实论文P:36057605详情，显示来源BIOPROJECT、sourceKey=PMID:36057605；关联查询截图仍在加载，未取得关联目标和跳转成功证据。该样本标题和年份缺失，也不适合完整字段验收。 | [005-2](005-2.png) |
| 6.2.1.2.2 步骤3 | 年度、主题、机构、作者、基金统计核对 | /api/research-snapshots/2/result?limitPerDimension=50；/api/research-snapshots/2/dimensions/{dimensionId}/publications?page=1&size=10 | /research-analysis → 选择快照2 → 五个统计区块 | 五维统计页面与接口200已取得。默认截图Top10，可切Top50；基金是资助方。仍需测试方独立样本汇总与实际结果逐项核对，截图本身不是正确性基准。 | [005-3](005-3.png) |
| 6.2.1.2.2 步骤4 | 人员、机构年度趋势及穿透 | /api/knowledge/entities/AUTHOR/{key}/trend?snapshotId=2；/api/knowledge/entities/INSTITUTION/{key}/trend?snapshotId=2；/api/knowledge/entities/{type}/{key}/records?snapshotId=2&fromYear=2020&toYear=2020 | /knowledge-discovery → 对象搜索与年度趋势 → 查看年度趋势 → 折线年份点 | 串行复核在快照2、scope=BIOSAMPLE下成功显示真实人员与机构年度趋势及成果列表，相关接口200。作者Xiangjian Zheng（Tianjin Medical University）6篇：2022年2、2023年1、2024年3。全来源仍存在超时；指标仅年度去重产出量，需独立样本逐项核验，不能直接认定综合能力评分通过。 | [005-4-AUTHOR](005-4-AUTHOR.png)、[005-4-INSTITUTION](005-4-INSTITUTION.png) |
| 6.2.1.4.1 步骤1 | 四类接口地址、鉴权、参数、响应字段 | /api/knowledge/contracts；/v3/api-docs；/swagger-ui/index.html | /knowledge-discovery → 服务接口说明；OpenAPI交互文档 | 契约接口200；页面展示地址/参数/边界；鉴权和详细返回字段请看requests.json里的contracts完整响应或OpenAPI，页面表格尚未逐项展示全部字段。 | [008-1](008-1.png) |
| 6.2.1.4.1 步骤2 | 数据库和数据实体请求/响应 | /api/databases；/api/databases/1；/api/knowledge/records/{id}?snapshotId=2 | /tool-recommend；/knowledge-discovery → 成果详情 | 数据库列表、id=1详情和论文P:36057605详情实际接口均200，页面截图齐备。论文样本标题/年份缺失，需换用完整的正式SJ-002样本核对字段。 | [008-2-database](008-2-database.png)、[008-2-entity](008-2-entity.png) |
| 6.2.1.4.1 步骤3 | 应用工具与集成检索请求 | /api/tools/28；/api/knowledge/search?snapshotId=2&target=TOOL&size=1；/api/knowledge/search?snapshotId=2 | /tool-recommend → 资源关联工具；/knowledge-discovery → 统一发现 | 工具28 Age Predictor接口、工具发现接口取得200；空词统一检索也有单独成功响应。工具接口提供元数据和官方入口，不执行远端算法；若契约要求运行任务，当前不满足。 | [008-3](008-3.png) |
| 6.2.1.4.1 步骤4 | 四类统一契约和记录归档 | /api/knowledge/contracts；/api/knowledge/search?target=INVALID | /knowledge-discovery → 服务接口说明；本目录requests.json | 已归档四类实际调用记录：数据库、实体、工具、集成检索均有200；非法target返回400。统一封装code/message/data/timestamp。仍需与正式SJ样本及独立预期字段逐一核对。 | [008-4](008-4.png) |

## 具体可调用例子

- 数据库列表：<http://127.0.0.1:8080/api/databases>
- 数据库3CDB详情：<http://127.0.0.1:8080/api/databases/1>
- 工具Age Predictor详情：<http://127.0.0.1:8080/api/tools/28>
- 固定快照2检索：<http://127.0.0.1:8080/api/knowledge/search?snapshotId=2&size=1>
- 固定快照2五维统计：<http://127.0.0.1:8080/api/research-snapshots/2/result?limitPerDimension=50>
- 完整作者搜索：<http://127.0.0.1:8080/api/knowledge/entities/AUTHOR?snapshotId=2&size=1>
- Xia Li（Harbin Medical University）年度趋势：<http://127.0.0.1:8080/api/knowledge/entities/AUTHOR/44b6a4e82d4a871e80cb77d276998a2f259d94b661c7e582f8176a12ce976ee5/trend?snapshotId=2>
- 同作者年度成果：<http://127.0.0.1:8080/api/knowledge/entities/AUTHOR/44b6a4e82d4a871e80cb77d276998a2f259d94b661c7e582f8176a12ce976ee5/records?snapshotId=2&fromYear=2020&toYear=2020&page=1&size=10>
- 四类契约：<http://127.0.0.1:8080/api/knowledge/contracts>
- 交互接口文档：<http://127.0.0.1:8080/swagger-ui/index.html>

key必须来自所选快照entities返回，不是Top50维度表的数字id。上面的作者来自本轮真实响应；趋势链接列为具体调用路径，不能误解为已取得其成功趋势响应。

## 演示前必须处理的缺口

1. 定位并修复知识发现全范围查询链路超时，补全筛选、排序、三类核心实体优先卡片、真实关联目标导航证据；已有BioSample范围的人员/机构趋势成功截图。
2. 建立包含资源的快照，使用确认的科技成果样本验证；接入真实专利后完成专利步骤。
3. 若“基金项目”要求具体项目编号，应补项目级搜索/展示/汇总；当前为资助方。
4. 明确“科研能力”可否使用年度去重产出量指标；若需评分、被引/影响力等，当前未提供。
5. 若工具服务要求提交并执行算法，需补执行接口及任务结果；当前只有目录和入口。
6. 准备SJ样本标识及独立预期汇总。当前输出是系统实测记录，不能替代独立预期结果。
