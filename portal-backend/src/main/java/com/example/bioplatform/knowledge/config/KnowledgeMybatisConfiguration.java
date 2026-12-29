package com.example.bioplatform.knowledge.config;

import org.apache.ibatis.mapping.DatabaseIdProvider;
import org.apache.ibatis.mapping.VendorDatabaseIdProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Properties;

/**
 * 联合旧目录表与新整理表时，MySQL需统一字符串排序规则；H2使用自身类型系统。
 */
@Configuration
public class KnowledgeMybatisConfiguration {
    @Bean
    public DatabaseIdProvider knowledgeDatabaseIdProvider() {
        var provider = new VendorDatabaseIdProvider();
        var names = new Properties();
        names.setProperty("MySQL", "mysql");
        names.setProperty("MariaDB", "mysql");
        names.setProperty("H2", "h2");
        provider.setProperties(names);
        return provider;
    }
}
