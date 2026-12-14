package com.example.bioplatform.research.collection.bioproject.service.relation;

import com.example.bioplatform.research.collection.bioproject.service.impl.BioProjectRelatedResourceResolver;
import com.example.bioplatform.research.collection.common.service.relation.*;
import com.example.bioplatform.research.collection.common.nativecollection.service.NativeHtmlTables;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

/** OMIX/GVM/BioSample已有项目编号时优先直读项目出版信息；不先用PMID获取cncbBanks。 */
@Component
@RequiredArgsConstructor
public class DirectBioProjectDiscoveryStrategy implements RelationDiscoveryStrategy {
    private final BioProjectRelatedResourceResolver projects;
    private final ObjectMapper json;
    private static final Set<String> SOURCES=Set.of("OMIX","GVM","BIOSAMPLE");
    /** 明确的策略编码及较高优先级；原Database Commons策略完全保留。 */
    @Override public String code() {return "BIOPROJECT_DIRECT";}
    @Override public int priority() {return 50;}
    @Override public boolean supports(RelationDiscoveryInput input) {
        return SOURCES.contains(input.databaseCode()) && !accessions(input.bioprojectAccession()).isEmpty();
    }
    /** 多个已保存项目逐个读取、同PMID去重，排除自己；只发现一层，不递归。 */
    @Override public RelationDiscoveryResult discover(RelationDiscoveryInput input,BeforeRequest control) throws Exception {
        var found=new LinkedHashMap<String,String>();var grants=json.createArrayNode();
        for(String accession:accessions(input.bioprojectAccession())) {
            control.run();
            String url="https://ngdc.cncb.ac.cn/bioproject/browse/"+accession;
            var data=RelationRunCache.resource("bioproject-direct:"+accession,()->projects.findRelatedPublications(accession,url));
            for(String pmid:data.pmids()) if(!pmid.equals(input.pmid())) found.putIfAbsent(pmid,url);
            if(data.grants()!=null&&data.grants().isArray()) data.grants().forEach(grants::add);
        }
        return new RelationDiscoveryResult(code(),found,List.of(),grants);
    }
    private static List<String> accessions(String value) {
        return value==null?List.of():NativeHtmlTables.ids(value,"\\bPRJ(?:CA|NA|EB|DA)[A-Z0-9]+\\b");
    }
}
