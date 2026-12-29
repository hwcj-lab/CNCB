package com.example.bioplatform.research.collection.bioproject.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.OffsetDateTime;
import java.util.*;

/** 单条失败的追加式审计记录；独立于扫描缓存保留，不能把读取失败冒充“无支持论文”。 */
final class BioProjectIssueLog {
    static Path path(String cacheFile) { return Path.of(cacheFile + ".issues.jsonl"); }

    static void append(Path file, String stage, String identifier, JsonNode existing, Exception error, ObjectMapper json) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        var row = json.createObjectNode();
        row.put("time", OffsetDateTime.now().toString());
        row.put("stage", stage); row.put("identifier", identifier);
        row.set("existingInformation", existing);
        var causes = row.putArray("errors");
        describe(error, causes, Collections.newSetFromMap(new IdentityHashMap<>()));
        Files.writeString(file, json.writeValueAsString(row) + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }

    private static void describe(Throwable error, com.fasterxml.jackson.databind.node.ArrayNode rows, Set<Throwable> seen) {
        if (error == null || !seen.add(error) || rows.size() >= 20) return;
        rows.addObject().put("type", error.getClass().getSimpleName()).put("message", Objects.toString(error.getMessage(), ""));
        describe(error.getCause(), rows, seen);
        for (var suppressed : error.getSuppressed()) describe(suppressed, rows, seen);
    }

    /** 仅在人工查询或任务收尾时读取；状态轮询只返回路径，不反复扫描文件。 */
    static Map<String, Object> read(Path file, int limit, ObjectMapper json) throws IOException {
        var recent = new ArrayDeque<JsonNode>(); long count = 0;
        if (Files.exists(file)) try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank()) continue;
                count++;
                if (recent.size() == limit) recent.removeFirst();
                try { recent.addLast(json.readTree(line)); }
                catch (IOException ex) { recent.addLast(json.createObjectNode().put("unreadableLine", count).put("error", ex.getMessage())); }
            }
        }
        return Map.of("file", file.toString(), "total", count, "items", List.copyOf(recent));
    }
}
