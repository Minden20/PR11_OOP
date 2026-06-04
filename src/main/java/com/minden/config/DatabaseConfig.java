package com.minden.config;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.h2.jdbcx.JdbcDataSource;

public class DatabaseConfig {

    public static DataSource createDataSource() {
        JdbcDataSource ds = new JdbcDataSource();
        String dbPath = "./data/worker_db";
        ds.setURL("jdbc:h2:" + dbPath + ";DB_CLOSE_DELAY=-1");
        ds.setUser("sa");
        ds.setPassword("");
        return ds;
    }

    public static void runMigrations(DataSource dataSource) {
        Flyway flyway = Flyway.configure()
                .dataSource(dataSource)
                .locations("classpath:db/migration")
                .load();

        flyway.repair();
        var result = flyway.migrate();
        System.out.printf(
                "Flyway: застосовано %d міграцій, поточна версія: %s%n",
                result.migrationsExecuted,
                result.targetSchemaVersion
        );
    }

    public static DataSource initialize() {
        DataSource ds = createDataSource();
        runMigrations(ds);
        return ds;
    }
}
