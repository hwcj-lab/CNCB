package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.omix.service.OmixCollectionSource;
import com.example.bioplatform.research.collection.gvm.service.GvmCollectionSource;
import com.example.bioplatform.research.collection.biosample.service.BioSampleCollectionSource;
import com.example.bioplatform.research.collection.common.nativecollection.model.NativeCollectionSeed;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.nio.charset.StandardCharsets;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** 使用调研时保存的官方响应节选，验证三种来源的解析和主文献归属口径。 */
class NativeSourceParsingTest {
    final ObjectMapper json=new ObjectMapper();
    String fixture(String name)throws Exception {
        try(var in=getClass().getResourceAsStream("/native-collection/"+name)) {
            return new String(java.util.Objects.requireNonNull(in).readAllBytes(),StandardCharsets.UTF_8);
        }
    }
    @Test void omixMatchesOnlyItsOwnPaperAmongThreeProjectPublications()throws Exception {
        var seed=new OmixCollectionSource(json).parse(fixture("omix-first.html")).get(0);
        assertEquals(List.of("OMIX267"),seed.accessions());
        assertEquals(List.of("PRJCA002715"),seed.projects());
        var matched=NativePublicationMatcher.select(seed,json.readTree(fixture("project-api.json")));
        assertEquals(1,matched.size());assertEquals("33257699",matched.get(0).path("pubmedId").asText());
        assertEquals("PMID:33257699",NativePublicationMatcher.key(matched.get(0),"PRJCA002715"));
    }
    @Test void gvmUsesRealAccessionAndProjectWithoutCopyingHugeSampleList()throws Exception {
        var root=json.readTree(fixture("gvm-page.json"));
        var page=new GvmCollectionSource(json).parse(root,root.path("pageNo").asLong(),root.path("pageSize").asInt());
        assertFalse(page.records().isEmpty());var seed=page.records().get(0);
        assertTrue(seed.accessions().get(0).startsWith("GVM"));assertFalse(seed.matchArticle());
        assertFalse(seed.rawJson().contains("biosample"));
        assertEquals(3,NativePublicationMatcher.select(seed,json.readTree(fixture("project-api.json"))).size());
        assertThrows(IllegalStateException.class,()->new GvmCollectionSource(json).parse(root,999,50));
    }
    @Test void gvmAcceptsAnyAccessionContainingGvmAndSkipsOtherRecords()throws Exception {
        var root=json.readTree("""
                {"pageNo":24,"pageSize":50,"totalCount":"1200","subdataList":[
                 {"accession":" GVMH000123.1 ","bioproject":"PRJCA002715"},
                 {"accession":"prefix-gvm-A&B","bioproject":"PRJCA002715"},
                 {"accession":null,"dataId":3},
                 {"accession":"OTHER0001","dataId":4}]}
                """);
        var page=new GvmCollectionSource(json).parse(root,24,50);
        assertEquals(2,page.records().size());assertEquals(4,page.scannedRows());assertTrue(page.complete());
        assertEquals("GVMH000123.1",page.records().get(0).accessions().get(0));
        assertTrue(page.records().get(1).sourceUrl().contains("prefix-gvm-A%26B"));
        var invalidOnly=json.readTree("{\"pageNo\":1,\"pageSize\":50,\"totalCount\":\"100\",\"subdataList\":[{\"accession\":null}]}");
        assertTrue(new GvmCollectionSource(json).parse(invalidOnly,1,50).records().isEmpty());
    }
    @Test void biosampleParsesNgdcTableOnlyAndRejectsWrongPage()throws Exception {
        var parser=new BioSampleCollectionSource(json);
        var first=parser.parse(fixture("biosample-first.html"),1,20);
        assertEquals("SAMC5009338",first.records().get(0).accessions().get(0));
        assertEquals(List.of("PRJCA039050"),first.records().get(0).projects());
        assertNull(first.records().get(0).title());assertFalse(first.records().get(0).matchArticle());
        var second=parser.parse(fixture("biosample-second.html"),2,50);
        assertNotEquals(first.records().get(0).key(),second.records().get(0).key());
        assertThrows(IllegalStateException.class,()->parser.parse(fixture("biosample-first.html"),2,20));
        assertThrows(IllegalStateException.class,()->parser.parse(fixture("biosample-first.html"),1,50));
        assertThrows(IllegalStateException.class,()->parser.parse("<html>Unavailable</html>",1,50));
    }
    @Test void ambiguousTitleOrConflictingDoiNeverGuessesPmid()throws Exception {
        var seed=new NativeCollectionSeed("s",List.of(),List.of("PRJCA1"),null,"10.1/a","Same title",null,null,"url","{}",true);
        var project=json.readTree("{\"listPublication\":[{\"pubmedId\":\"12345678\",\"doi\":\"10.1/b\",\"articleTitle\":\"Same title\"}]}");
        assertTrue(NativePublicationMatcher.select(seed,project).isEmpty());
        var noDoi=new NativeCollectionSeed("s",List.of(),List.of(),null,null,"Same title",null,null,"url","{}",true);
        project=json.readTree("{\"listPublication\":[{\"pubmedId\":\"12345678\",\"articleTitle\":\"Same title\"},{\"pubmedId\":\"23456789\",\"articleTitle\":\"Same title\"}]}");
        assertTrue(NativePublicationMatcher.select(noDoi,project).isEmpty());
        assertEquals("DOI:10.1/x",NativePublicationMatcher.key(json.readTree("{\"doi\":\"https://doi.org/10.1/X\"}"),"P"));
        assertTrue(NativePublicationMatcher.key(json.readTree("{\"articleTitle\":\"No PMID\"}"),"P").startsWith("TITLE:"));
    }
    @Test void biosampleGroupsSameProjectBeforeRequestsAndPreservesAllSampleAccessions()throws Exception {
        var parser=new BioSampleCollectionSource(json);
        String a=sampleRow("SAMC100001","PRJCA002715"),b=sampleRow("SAMC100002","PRJCA002715");
        var first=parser.parse(samplePage(a+b+a),1,50);
        assertEquals(3,first.scannedRows());assertEquals(1,first.records().size());
        assertEquals(List.of("SAMC100001","SAMC100002"),first.records().get(0).accessions());
        assertEquals(3,NativePublicationMatcher.select(first.records().get(0),json.readTree(fixture("project-api.json"))).size());
        var reordered=parser.parse(samplePage(b+a),1,50);
        assertEquals(first.records().get(0).key(),reordered.records().get(0).key());
        var later=parser.parse(samplePage(sampleRow("SAMC100003","PRJCA002715")),1,50);
        assertNotEquals(first.records().get(0).key(),later.records().get(0).key());
        var mixed=parser.parse(samplePage(a+sampleRow("SAMC100004","PRJCA039050")),1,50);
        assertEquals(2,mixed.records().size());
    }
    private String sampleRow(String sample,String project) {
        return "<tr><td>"+sample+"</td><td>Sample</td><td>Human</td><td>"+project+"</td><td>Organization</td><td>2026-12-04</td></tr>";
    }
    private String samplePage(String rows) {
        return "<table id=\"all_table\">"+rows+"</table> Total Items: 50 Page 1/1";
    }
}
