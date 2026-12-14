package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.common.service.relation.RelationIdentifierResolver;
import com.example.bioplatform.common.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import java.util.Map;
import java.util.Set;

/** 三个新来源支持PMID、DOI及来源稳定键；不把一个对应多篇文章的资源编号强行当唯一文献。 */
@Component
public class NativeRelationIdentifierResolver implements RelationIdentifierResolver {
    @Override public boolean supports(String code) {return Set.of("OMIX","GVM","BIOSAMPLE").contains(code);}
    @Override public int priority() {return 100;}
    @Override public Identifier resolve(String database,Map<String,String> identifiers) {
        String pmid=identifiers.get("pmid");
        if(pmid!=null&&pmid.trim().matches("[1-9][0-9]{5,11}"))return new Identifier("PMID",pmid.trim());
        String doi=NativePublicationMatcher.doi(identifiers.get("doi"));
        if(doi.matches("10\\.[0-9]{4,9}/\\S+"))return new Identifier("DOI",doi);
        String key=identifiers.getOrDefault("sourcekey",identifiers.get("sourceKey"));
        if(key!=null&&key.length()<=400&&key.matches("(?:PMID|DOI|TITLE):.+"))return new Identifier("SOURCE_KEY",key);
        throw new BusinessException(HttpStatus.BAD_REQUEST,"NATIVE_PUBLICATION_IDENTIFIER_REQUIRED","请提供pmid、doi或sourceKey；资源编号请先查publication-resources确认对应文献");
    }
}
