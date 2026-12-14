# EWAS 独立主文献采集

## 范围与链路

- 普通文献页：<https://ngdc.cncb.ac.cn/ewas/browse?target=publication>。
- 因果文献页：<https://ngdc.cncb.ac.cn/ewas/browseMR> 的 Publications。
- 已核实页面脚本分别请求 `/ewas/browse/publication`、`/ewas/browseMR/publication_causation`，响应为 `total + content`。普通接口使用 `limit`，因果接口使用 `size`，都支持 `offset`；采集器同时传入两个大小参数，按实际返回条数推进偏移。
- 先分页保存列表原文与PMID，再对本作业唯一PMID逐篇补全。两个列表的重复PMID只补一次，原文按 `association` / `causation` 合并保留。
- 复用 `PublicationMetadataEnricher`：用列表已有PMID读取OpenLB，正常空响应时以同一PMID回退PubMed；不按标题或DOI搜索、猜补PMID。
- 复用公共作者、机构、grants和关键词处理；本采集器不设置项目编号，不进入BioProject链接或任何关联发现分支。
- 直接写 `ewas_publication`，明确 `is_primary=1`。不检查 `cncbBanks` 是否为空，不按它分流到其他数据库；已有 `is_related` 标记不被清除。
- 主表写入、兼容整合表同步、PMID队列完成和进度提交在同一个事务中。数据整理和快照仍需之后手工调用，不自动启动。

## 数据库安装

先执行 [迁移SQL](../database/task2-ewas-collection-20261203.sql)。原 `ewas_publication` 沿用现有结构，不ALTER已有文献表；不存在时从 `openlb_publication` 复制结构。

新增两张任务表：

| 表 | 用途 |
|---|---|
| `ewas_collection_job` | 阶段、列表入口、页偏移、扫描计数与作业错误；运行槽唯一索引限制一个运行作业 |
| `ewas_collection_task` | 同作业PMID去重、两个入口的原文、补全状态、尝试次数及 `last_error` |

`rows_scanned` 是列表行扫描量，包含重复PMID；`taskCounts` 才是本作业按PMID去重后的状态计数。`metadata_processed` 是尝试次数，重试也计入，不是新增文献量。

## 接口

首次采集、停止/失败后续传：

```http
POST /api/collection/ewas/jobs/start
Content-Type: application/json

{"pageSize":100,"minDelayMs":800,"maxAttempts":3}
```

- `GET /api/collection/ewas/status`：查询作业、当前PMID和队列计数。
- `POST /api/collection/ewas/jobs/stop`：安全停止当前EWAS作业。
- `POST /api/collection/ewas/jobs/restart`：相同body，放弃旧页偏移、新建完整扫描；不删除历史文献和旧任务。
- `POST /api/collection/ewas/jobs/recover`：仅确认旧进程退出后使用，将遗留RUNNING任务恢复为STOPPED；随后再调用start。不自动采集。

停止/失败后start沿用原作业及已保存页大小，失败PMID重新转为PENDING，成功/EMPTY项不重做。上次SUCCESS后再start创建新扫描，可更新上游新增或变化文献。

## 空值、失败与数据更新

- 空PMID或不合法PMID计入 `rows_skipped`，不伪造文献标识。
- 元数据正常不存在：原页面文献仍入库，任务标记 `EMPTY`。
- 单篇网络/业务错误/解析异常：原页面文献仍入库，任务标记 `FAILED`，原因存 `ewas_collection_task.last_error`，继续下一篇；再次start可补采。
- 列表请求失败或提前空页：停止并保留本页游标，不能把未读取的整页当作采集完成。
- 数据库写入或整合同步失败：本条事务回滚，保留PENDING断点并停止作业。
- 已有作者、基金和资源链接使用公共JSON合并，空新值不清空旧值；详情补全失败也保留旧元数据原文。
- 本地列表记录持久化后补全期间不再翻上游页；但列表分页扫描本身不是上游数据库的一致性快照。若上游采集中发生大量插入/删除导致页位置变化，使用restart完整复扫核对。重复页会明确报错且不推进偏移。

可导入 [EWAS测试接口JSON](apipost/task2-ewas-collection-20261203.json)，按实际需要调用，不要整集合执行停止、恢复与重启操作。
