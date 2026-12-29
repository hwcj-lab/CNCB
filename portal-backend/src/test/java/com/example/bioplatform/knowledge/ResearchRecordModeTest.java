package com.example.bioplatform.knowledge;

import com.example.bioplatform.research.statistics.prepared.model.ResearchRecordMode;
import com.example.bioplatform.research.statistics.vo.ResearchSnapshotDetail;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 验证旧快照解释和三类分项，避免升级后资源或专利被算作论文。 */
class ResearchRecordModeTest {
    @Test void legacyFlagsRemainCompatibleAndExplicitModesWin(){
        assertEquals(ResearchRecordMode.PAPER,ResearchRecordMode.resolve(null,false));
        assertEquals(ResearchRecordMode.PAPER_RESOURCE,ResearchRecordMode.resolve(null,true));
        assertEquals(ResearchRecordMode.PATENT,ResearchRecordMode.resolve("patent",true));
        assertTrue(ResearchRecordMode.RESOURCE.includesResources());
        assertFalse(ResearchRecordMode.PATENT.includesResources());
        assertThrows(IllegalArgumentException.class,()->ResearchRecordMode.resolve("UNKNOWN",false));
    }
    @Test void detailSeparatesPaperResourceAndPatentCounts(){
        var detail=new ResearchSnapshotDetail();detail.setIncludeResources(true);
        assertEquals("PAPER_RESOURCE",detail.getRecordMode());
        detail.setRecordMode("ALL");detail.setPublicationCount(10);detail.setResourceCount(3L);detail.setPatentCount(2L);
        assertEquals(5,detail.getLiteratureCount());assertEquals(10,detail.getRecordCount());
    }
}
