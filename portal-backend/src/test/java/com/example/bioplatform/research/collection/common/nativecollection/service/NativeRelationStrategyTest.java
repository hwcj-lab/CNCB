package com.example.bioplatform.research.collection.common.nativecollection.service;

import com.example.bioplatform.research.collection.bioproject.service.impl.BioProjectRelatedResourceResolver;
import com.example.bioplatform.research.collection.bioproject.service.relation.DirectBioProjectDiscoveryStrategy;
import com.example.bioplatform.research.collection.common.service.RelatedResourceData;
import com.example.bioplatform.research.collection.common.service.relation.RelationDiscoveryInput;
import com.example.bioplatform.research.collection.common.service.relation.RelationIdentifierFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 已保存项目直接发现一层关联；不能改变Database Commons的原资源链接策略。 */
class NativeRelationStrategyTest {
    @Test void projectStrategyExcludesSelfAndDeduplicatesAcrossProjects()throws Exception {
        var resolver=mock(BioProjectRelatedResourceResolver.class);var json=new ObjectMapper();
        when(resolver.findRelatedPublications(eq("PRJCA002715"),anyString())).thenReturn(new RelatedResourceData(List.of("33257699","35210398"),json.createArrayNode()));
        when(resolver.findRelatedPublications(eq("PRJCA039050"),anyString())).thenReturn(new RelatedResourceData(List.of("35210398","41747244"),json.createArrayNode()));
        var strategy=new DirectBioProjectDiscoveryStrategy(resolver,json);
        for(String source:List.of("OMIX","GVM","BIOSAMPLE"))assertTrue(strategy.supports(new RelationDiscoveryInput(source,"PMID","33257699","33257699","[]","PRJCA002715",false)));
        var result=strategy.discover(new RelationDiscoveryInput("OMIX","PMID","33257699","33257699","[]","PRJCA002715,PRJCA039050",false),()->{});
        assertEquals(2,result.pmids().size());assertFalse(result.pmids().containsKey("33257699"));
        assertEquals("BIOPROJECT_DIRECT",result.strategy());
        assertFalse(strategy.supports(new RelationDiscoveryInput("DATABASECOMMONS","PMID","33257699","33257699","[]","PRJCA002715",false)));
        verify(resolver,times(2)).findRelatedPublications(anyString(),anyString());
    }
    @Test void networkFailureIsNotConvertedIntoEmptyPublicationList()throws Exception {
        var resolver=mock(BioProjectRelatedResourceResolver.class);
        when(resolver.findRelatedPublications(anyString(),anyString())).thenThrow(new java.io.IOException("timeout"));
        var strategy=new DirectBioProjectDiscoveryStrategy(resolver,new ObjectMapper());
        assertThrows(java.io.IOException.class,()->strategy.discover(new RelationDiscoveryInput("GVM","PMID","12345678","12345678","[]","PRJCA039050",false),()->{}));
    }
    @Test void sharedIdentifierFactoryRetainsNativeSourceKeyAfterNormalizingParameterNames() {
        var factory=new RelationIdentifierFactory(List.of(new NativeRelationIdentifierResolver()));
        var id=factory.resolve("OMIX",java.util.Map.of("sourceKey","TITLE:abc"));
        assertEquals("SOURCE_KEY",id.type());assertEquals("TITLE:abc",id.value());
    }
}
