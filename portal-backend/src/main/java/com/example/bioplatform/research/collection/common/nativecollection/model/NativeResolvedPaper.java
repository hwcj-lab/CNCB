package com.example.bioplatform.research.collection.common.nativecollection.model;

import com.fasterxml.jackson.databind.JsonNode;

/** 当前资源与一个已确认出版记录的关系；项目文献、项目基金保留原始结构。 */
public record NativeResolvedPaper(String key,String project,JsonNode paper,JsonNode grants) { }
