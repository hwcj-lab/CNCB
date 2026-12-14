package com.example.bioplatform.research.collection.common.nativecollection.model;

import java.util.List;

/** 原库一条文章或资源线索；资源编号与项目编号独立保存，不当成PMID。 */
public record NativeCollectionSeed(String key, List<String> accessions, List<String> projects,
                                   String pmid, String doi, String title, String journal, Integer year,
                                   String sourceUrl, String rawJson, boolean matchArticle) { }
