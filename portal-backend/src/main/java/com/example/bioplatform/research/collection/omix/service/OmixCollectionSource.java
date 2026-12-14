package com.example.bioplatform.research.collection.omix.service;

import com.example.bioplatform.research.collection.common.nativecollection.model.NativeCollectionSeed;
import com.example.bioplatform.research.collection.common.nativecollection.service.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.nio.file.*;
import java.util.List;

/** OMIX文章表是服务端完整HTML；每个作业固定一份解析后的列表，续传不漂移行号。 */
@Component
@RequiredArgsConstructor
public class OmixCollectionSource implements NativeCollectionSource {
    private final ObjectMapper json;
    @Override public String code() { return "OMIX"; }
    @Override public Page read(long page, int size, Path snapshot, NativeCollectionHttp http) throws Exception {
        if (!Files.exists(snapshot)) {
            if (page != 1) throw new IllegalStateException("OMIX固定列表缺失，需restart新建扫描，不能沿用旧页号");
            var seeds = parse(http.get("https://ngdc.cncb.ac.cn/omix/statistics"));
            Files.createDirectories(snapshot.getParent());
            Path temp = snapshot.resolveSibling(snapshot.getFileName() + ".part");
            Files.writeString(temp, json.writeValueAsString(seeds));
            Files.move(temp, snapshot, StandardCopyOption.REPLACE_EXISTING);
        }
        List<NativeCollectionSeed> records = json.readValue(snapshot.toFile(), json.getTypeFactory().constructCollectionType(List.class, NativeCollectionSeed.class));
        int from = Math.toIntExact(Math.min(records.size(), (page - 1) * size));
        int until = Math.min(records.size(), from + size);
        List<NativeCollectionSeed> batch = records.subList(from, until);
        return new Page(batch, until >= records.size(), records.size());
    }
    /** 一行就是一篇页面文章；仅取该行DOI、标题、项目和OMIX编号。 */
    public List<NativeCollectionSeed> parse(String html) throws Exception {
        var result = new java.util.ArrayList<NativeCollectionSeed>();
        for (var cells : NativeHtmlTables.rows(NativeHtmlTables.table(html, "papers-table"))) {
            if (cells.size() < 7) throw new IllegalStateException("OMIX文章表列数变化");
            String title = NativeHtmlTables.plain(cells.get(2));
            String doi = NativeHtmlTables.plain(cells.get(3));
            doi = doi.replaceFirst("(?i)^https?://(?:dx\\.)?doi\\.org/", "").toLowerCase(java.util.Locale.ROOT);
            if (doi.equals("-") || doi.equals("n/a")) doi = "";
            var projects = NativeHtmlTables.ids(cells.get(5), "PRJ(?:CA|NA|EB|DA)[A-Z0-9]+");
            var accessions = NativeHtmlTables.ids(cells.get(6), "OMIX[0-9]+");
            String year = NativeHtmlTables.plain(cells.get(4));
            var raw = json.createObjectNode().put("title",title).put("doi",doi).put("journal",NativeHtmlTables.plain(cells.get(1)))
                    .put("publishTime",year).set("cells", json.valueToTree(cells));
            String key = com.example.bioplatform.research.common.PublicationValues.sha(title + "\u001f" + doi + projects + accessions);
            result.add(new NativeCollectionSeed(key,accessions,projects,null,doi,title,NativeHtmlTables.plain(cells.get(1)),
                    year.matches("[12][0-9]{3}.*") ? Integer.valueOf(year.substring(0,4)) : null,
                    accessions.isEmpty()?"https://ngdc.cncb.ac.cn/omix/statistics#articles":"https://ngdc.cncb.ac.cn/omix/release/"+accessions.get(0),raw.toString(),true));
        }
        if (result.isEmpty()) throw new IllegalStateException("OMIX文章表为空，不能确认完整列表");
        return result;
    }
}
