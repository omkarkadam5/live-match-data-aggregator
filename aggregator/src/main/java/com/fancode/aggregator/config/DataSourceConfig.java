package com.fancode.aggregator.config;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * SQLite data source.
 *
 * <ul>
 *   <li>WAL journal: readers do not block the writer, and the writer does not block readers.</li>
 *   <li>busy_timeout: a writer waits for the write lock instead of failing immediately.</li>
 *   <li>IMMEDIATE transactions: a transaction takes the write lock at BEGIN, so two transactions can never
 *       both read and then deadlock trying to upgrade to a write lock.</li>
 *   <li>synchronous is left at SQLite's default (FULL), so a committed transaction survives a process crash
 *       before we acknowledge a webhook.</li>
 * </ul>
 */
@Configuration
public class DataSourceConfig {

    @Bean
    public DataSource dataSource(AggregatorProperties properties) throws IOException {
        Path dbFile = Path.of(properties.dbPath()).toAbsolutePath();
        Files.createDirectories(dbFile.getParent());

        SQLiteConfig sqlite = new SQLiteConfig();
        sqlite.setJournalMode(SQLiteConfig.JournalMode.WAL);
        sqlite.setBusyTimeout(10_000);
        sqlite.enforceForeignKeys(true);
        sqlite.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);

        SQLiteDataSource sqliteDataSource = new SQLiteDataSource(sqlite);
        sqliteDataSource.setUrl("jdbc:sqlite:" + dbFile);

        HikariConfig pool = new HikariConfig();
        pool.setDataSource(sqliteDataSource);
        pool.setPoolName("sqlite");
        pool.setMaximumPoolSize(4);
        return new HikariDataSource(pool);
    }
}
