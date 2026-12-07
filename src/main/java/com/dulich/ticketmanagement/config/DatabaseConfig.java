package com.dulich.ticketmanagement.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;

@Configuration
public class DatabaseConfig {

    private static final Logger log = LoggerFactory.getLogger(DatabaseConfig.class);
    private static final String SCHEMA_VERSION = "10.5";
    private static final String SQL_SERVER_VERSION = """
            SELECT CAST(value AS NVARCHAR(30)) FROM sys.extended_properties
            WHERE class=0 AND name='WebDuLich.SchemaVersion'
            """;
    private static final String POSTGRES_VERSION =
            "SELECT obj_description(to_regnamespace('tobigo'), 'pg_namespace')";

    @Bean
    public CommandLineRunner requireApprovedSchema(DataSource dataSource) {
        return args -> {
            try (var connection = dataSource.getConnection();
                 var statement = connection.createStatement()) {
                String database = connection.getMetaData().getDatabaseProductName();
                boolean postgres = "PostgreSQL".equals(database);
                try (var version = statement.executeQuery(postgres ? POSTGRES_VERSION : SQL_SERVER_VERSION)) {
                    String expected = postgres ? "TobiGo schema " + SCHEMA_VERSION : SCHEMA_VERSION;
                    if (!version.next() || !expected.equals(version.getString(1))) {
                        String migration = postgres ? "docs/RENDER.md" : "docs/DB10.md";
                        throw new IllegalStateException(
                                "CSDL cần schema " + SCHEMA_VERSION + ". Chạy migration có sao lưu theo " + migration + ".");
                    }
                }
                log.info("Đã kết nối {} và xác minh schema {}.", database, SCHEMA_VERSION);
            }
        };
    }
}
