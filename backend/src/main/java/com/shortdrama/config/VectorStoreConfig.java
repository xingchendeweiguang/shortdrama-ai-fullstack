package com.shortdrama.config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import com.zaxxer.hikari.HikariDataSource;

/**
 * RAG 向量库独立数据源配置（双库隔离：MySQL 3306 存业务数据，PostgreSQL 5432 存向量知识库）
 */
@Configuration
public class VectorStoreConfig {

    /**
     * 独立注册连 PostgreSQL(shortdrama_rag) 的 JdbcTemplate，
     * 命名 "ragJdbcTemplate" 防止与 Spring Boot 默认的 MySQL JdbcTemplate 冲突
     */
    @Bean("ragJdbcTemplate")
    public JdbcTemplate ragJdbcTemplate() {
        HikariDataSource ds = new HikariDataSource();
        ds.setJdbcUrl("jdbc:postgresql://localhost:5432/shortdrama_rag");
        ds.setUsername("postgres");
        ds.setPassword("root");
        return new JdbcTemplate(ds);
    }

    /**
     * 复用同一个 ragJdbcTemplate 构建 pgvector 向量存储（512 维对齐本地中文 bge-small-zh-v1.5 + 余弦距离 + HNSW 索引）
     */
    @Bean
    public VectorStore vectorStore(@Qualifier("ragJdbcTemplate") JdbcTemplate ragJdbcTemplate,
            EmbeddingModel embeddingModel) {
        return PgVectorStore.builder(ragJdbcTemplate, embeddingModel)
                .dimensions(512)
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .indexType(PgVectorStore.PgIndexType.HNSW)
                .initializeSchema(true)
                .build();
    }

}
