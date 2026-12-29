# 页面访问性能测试记录

测试日期：2026-12-19。通过 JMeter 5.6.3 桌面执行。仅发送页面 GET 请求，不执行数据修改。

| 页面 | 负载 | 请求数 | HTTP 200 | 平均 | 最短 | 最长 | P95 | 超过1000ms |
|---|---|---:|---:|---:|---:|---:|---:|---:|
| /cms/admin/manage/bioentries | 1线程，顺序10次 | 10 | 10 | 39ms | 37ms | 44ms | 44ms | 0 |
| /cms/admin/manage/tools | 500线程集合后各请求一次 | 500 | 500 | 8225.08ms | 311ms | 12147ms | 12079ms | 499 |

tools 请求发起时间跨度为52ms，全部完成，无请求失败。本轮500线程集中访问下未达到全部响应不超过1秒的要求。bioentries 本轮10次单线程页面请求均低于1秒。

脚本：page-bioentries-response.jmx、page-tools-500.jmx。
原始结果：page-bioentries-response-results.jtl、page-tools-500-results.jtl。

范围限制：共用一个已登录会话，未测试独立500账号。只测HTML请求，不包含浏览器渲染、后续JavaScript请求、配置保存、数据检索、维护、调度执行或新协议接入。HTTP 200断言不能独立验证页面业务内容。以上数据不能用于认定实际操作接口或应用调度性能达标；持续并发稳定性亦未测试。未单独测试tools在单用户条件下的1秒响应指标。
