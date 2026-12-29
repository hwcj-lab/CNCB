package com.example.bioplatform.knowledge.controller;

import com.example.bioplatform.common.ApiResponse;
import com.example.bioplatform.knowledge.model.*;
import com.example.bioplatform.knowledge.service.KnowledgeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 新增知识发现能力统一放在/api/knowledge下，原有采集及统计接口不迁移。
 */
@RestController
@RequestMapping("/api/knowledge")
@RequiredArgsConstructor
@Validated
@Tag(name = "知识发现", description = "统一元数据检索、显式词表扩展、对象发现、年度趋势及成果详情")
public class KnowledgeController {
    private final KnowledgeService service;

    @GetMapping("/search")
    @Operation(summary = "统一检索冻结成果元数据，优先展示命中实体")
    public ApiResponse<Map<String, Object>> search(@Valid @ModelAttribute DiscoveryRequest request) {
        return ApiResponse.ok(service.search(request));
    }

    @GetMapping("/options")
    @Operation(summary = "查询数据类型、学科、来源及类型编码：1论文、2科研数据成果、3专利")
    public ApiResponse<Map<String, Object>> options(@RequestParam(required = false) Long snapshotId) {
        return ApiResponse.ok(service.options(snapshotId));
    }

    @GetMapping("/entities/{type}")
    @Operation(summary = "搜索全部作者、机构或资助方，不受前50排名限制")
    public ApiResponse<Map<String, Object>> entities(@PathVariable String type, @Valid @ModelAttribute DiscoveryRequest request) {
        return ApiResponse.ok(service.entities(type, request));
    }

    @GetMapping("/entities/{type}/{key}/trend")
    @Operation(summary = "固定对象按发表或发布年份统计产出变化")
    public ApiResponse<Map<String, Object>> trend(@PathVariable String type, @PathVariable @Pattern(regexp = "[a-fA-F0-9]{64}") String key, @Valid @ModelAttribute DiscoveryRequest request) {
        return ApiResponse.ok(service.trend(type, key, request));
    }

    @GetMapping("/entities/{type}/{key}/records")
    @Operation(summary = "查看对象或年度趋势点对应的成果记录")
    public ApiResponse<Map<String, Object>> records(@PathVariable String type, @PathVariable @Pattern(regexp = "[a-fA-F0-9]{64}") String key, @Valid @ModelAttribute DiscoveryRequest request) {
        return ApiResponse.ok(service.entityRecords(type, key, request));
    }

    @GetMapping("/records/{id}")
    @Operation(summary = "按统一检索记录键读取科研成果元数据详情")
    public ApiResponse<Map<String, Object>> record(@PathVariable @Size(max = 100) String id, @Valid @ModelAttribute DiscoveryRequest request) {
        return ApiResponse.ok(service.record(id, request));
    }

    @GetMapping("/contracts")
    @Operation(summary = "四类服务的调用说明，统一使用ApiResponse和可读业务错误")
    public ApiResponse<List<Map<String, Object>>> contracts() {
        return ApiResponse.ok(service.contracts());
    }
}
