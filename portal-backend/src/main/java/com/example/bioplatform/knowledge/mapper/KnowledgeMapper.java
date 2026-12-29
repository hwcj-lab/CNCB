package com.example.bioplatform.knowledge.mapper;

import com.example.bioplatform.knowledge.model.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 知识发现模块的只读联合查询；原有采集、整理、快照的写入链路保持独立。
 */
@Mapper
public interface KnowledgeMapper {
    DiscoverySnapshot snapshot(@Param("id") Long id);

    List<DiscoveryHit> search(@Param("q") DiscoveryScope scope);

    long count(@Param("q") DiscoveryScope scope);

    List<DiscoveryFacet> kinds(@Param("q") DiscoveryScope scope);

    List<DiscoveryFacet> dataTypes();

    List<String> databaseNamesForType(@Param("type") String type);

    List<DiscoveryEntity> entities(@Param("q") DiscoveryScope scope);

    long entityTotal(@Param("q") DiscoveryScope scope);

    List<String> entityAliasKeys(@Param("q") DiscoveryScope scope);

    DiscoveryEntity entity(@Param("q") DiscoveryScope scope);

    List<DiscoveryYear> trend(@Param("q") DiscoveryScope scope);

    long entityCount(@Param("q") DiscoveryScope scope);

    List<DiscoverySource> recordSources(@Param("q") DiscoveryScope scope);

    List<DiscoveryEntity> recordMembers(@Param("q") DiscoveryScope scope);
}
