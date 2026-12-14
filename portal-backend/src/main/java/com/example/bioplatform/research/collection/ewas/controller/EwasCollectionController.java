package com.example.bioplatform.research.collection.ewas.controller;

import com.example.bioplatform.common.ApiResponse;
import com.example.bioplatform.research.collection.ewas.dto.EwasCollectionStartRequest;
import com.example.bioplatform.research.collection.ewas.service.EwasCollectionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/**
 * EWAS主文献采集入口；仅协调任务，页面请求和数据处理放在service。
 */
@RestController
@RequestMapping("/api/collection/ewas")
@RequiredArgsConstructor
public class EwasCollectionController {
    /**
     * EWAS任务服务，不调用关联采集Controller或服务。
     */
    private final EwasCollectionService service;

    /**
     * 开始普通与因果两个列表的主文献采集，失败/停止则继续原任务。
     */
    @PostMapping("/jobs/start")
    public ApiResponse<?> start(@Valid @RequestBody(required = false) EwasCollectionStartRequest request) {
        return ApiResponse.ok(service.start(config(request), false));
    }

    /**
     * 放弃原分页位置新建完整扫描，不删除已入库文献和旧任务。
     */
    @PostMapping("/jobs/restart")
    public ApiResponse<?> restart(@Valid @RequestBody(required = false) EwasCollectionStartRequest request) {
        return ApiResponse.ok(service.start(config(request), true));
    }

    /**
     * 停止当前EWAS采集，不影响OpenLB、GenBase、GSA等作业。
     */
    @PostMapping("/jobs/stop")
    public ApiResponse<?> stop() {
        return ApiResponse.ok(service.stop());
    }

    /**
     * 查询当前阶段、分页偏移和PMID补全成功/失败数。
     */
    @GetMapping("/status")
    public ApiResponse<?> status() {
        return ApiResponse.ok(service.status());
    }

    /**
     * 仅旧进程已退出时使用；恢复后调用start，不会自动发起采集。
     */
    @PostMapping("/jobs/recover")
    public ApiResponse<?> recover() {
        return ApiResponse.ok(service.recover());
    }

    /**
     * 空body使用默认配置，参数校验由Bean Validation统一处理。
     */
    private static EwasCollectionStartRequest config(EwasCollectionStartRequest request) {
        return request == null ? new EwasCollectionStartRequest(null, null, null) : request;
    }
}
