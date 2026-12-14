package com.example.bioplatform.research.collection.ewas.service;

import com.example.bioplatform.research.collection.ewas.dto.EwasCollectionStartRequest;
import java.util.Map;

/** EWAS独立主文献采集任务接口，与公共关联作业入口分开。 */
public interface EwasCollectionService {
    /** 首次/成功后创建新扫描；停止/失败时恢复原作业；restart显式新建扫描。 */
    Map<String, Object> start(EwasCollectionStartRequest request, boolean restart);
    /** 请求安全停止；当前请求结束后保留已提交任务断点。 */
    Map<String, Object> stop();
    /** 查询内存执行状态、持久化断点和去重后任务数量。 */
    Map<String, Object> status();
    /** 确认旧进程已退出后，恢复遗留RUNNING作业为STOPPED。 */
    Map<String, Object> recover();
}
