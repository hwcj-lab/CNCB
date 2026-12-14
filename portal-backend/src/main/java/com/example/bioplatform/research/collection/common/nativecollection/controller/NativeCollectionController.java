package com.example.bioplatform.research.collection.common.nativecollection.controller;

import com.example.bioplatform.common.ApiResponse;
import com.example.bioplatform.research.collection.common.nativecollection.model.NativeCollectionRequest;
import com.example.bioplatform.research.collection.common.nativecollection.service.NativeCollectionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/** 独立采集共用控制面；来源工厂根据路径编码分派，关联仍使用原publication-relations总接口。 */
@RestController
@RequestMapping("/api/collection")
@RequiredArgsConstructor
@Validated
public class NativeCollectionController {
    private final NativeCollectionService service;
    /** 与既有GenBase/GSA/EWAS一致的独立来源启动地址。 */
    @PostMapping("/{databaseCode:omix|gvm|biosample}/jobs/start")
    public ApiResponse<?> start(@PathVariable String databaseCode,@Valid @RequestBody(required=false) NativeCollectionRequest request) {return ApiResponse.ok(service.start(databaseCode,config(request),false));}
    /** 显式新建完整扫描，不删除已保存文献。 */
    @PostMapping("/{databaseCode:omix|gvm|biosample}/jobs/restart")
    public ApiResponse<?> restart(@PathVariable String databaseCode,@Valid @RequestBody(required=false) NativeCollectionRequest request) {return ApiResponse.ok(service.start(databaseCode,config(request),true));}
    /** 安全停止所选来源。 */
    @PostMapping("/{databaseCode:omix|gvm|biosample}/jobs/stop")
    public ApiResponse<?> stop(@PathVariable String databaseCode) {return ApiResponse.ok(service.stop(databaseCode));}
    /** 旧进程退出后恢复遗留RUNNING状态。 */
    @PostMapping("/{databaseCode:omix|gvm|biosample}/jobs/recover")
    public ApiResponse<?> recover(@PathVariable String databaseCode) {return ApiResponse.ok(service.recover(databaseCode));}
    /** 查看所选来源游标及线索、文献去重计数。 */
    @GetMapping("/{databaseCode:omix|gvm|biosample}/status")
    public ApiResponse<?> status(@PathVariable String databaseCode) {return ApiResponse.ok(service.status(databaseCode));}
    /** 分页查看文献对应的原库编号；key示例PMID:33257699。 */
    @GetMapping("/{databaseCode:omix|gvm|biosample}/publication-resources")
    public ApiResponse<?> resources(@PathVariable String databaseCode,@RequestParam String key,
            @RequestParam(defaultValue="1") @Min(1) int page,@RequestParam(defaultValue="50") @Min(1) @Max(200) int size) {
        return ApiResponse.ok(service.resources(databaseCode,key,page,size));
    }
    private static NativeCollectionRequest config(NativeCollectionRequest request) {return request==null?new NativeCollectionRequest(null,null,null,null):request;}
}
