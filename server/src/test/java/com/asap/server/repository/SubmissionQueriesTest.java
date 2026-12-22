package com.asap.server.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.sql.DataSource;

import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import jakarta.persistence.EntityManagerFactory;

@SpringJUnitConfig(SubmissionQueriesTest.Config.class)
class SubmissionQueriesTest {
    private static final List<String> sqlStatements = new ArrayList<>();

    @Configuration
    @EnableTransactionManagement
    @EnableJpaRepositories(basePackageClasses = CodeBattleSubmissionRepository.class,
            includeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE,
                    classes = {CodeBattleSubmissionRepository.class, CodeBattleMatchRepository.class}))
    static class Config {
        @Bean
        DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:submission_queries_" + System.nanoTime()
                    + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        }

        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
            var factory = new LocalContainerEntityManagerFactoryBean();
            factory.setDataSource(dataSource);
            factory.setPackagesToScan("com.asap.server.domain");
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            factory.setJpaPropertyMap(Map.of(
                    "hibernate.hbm2ddl.auto", "none",
                    "hibernate.dialect", "org.hibernate.dialect.PostgreSQLDialect",
                    "hibernate.session_factory.statement_inspector",
                    (StatementInspector) sql -> {
                        sqlStatements.add(sql);
                        return sql;
                    }));
            return factory;
        }

        @Bean
        PlatformTransactionManager transactionManager(EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }
    }

    @Autowired DataSource dataSource;
    @Autowired CodeBattleSubmissionRepository submissions;
    @Autowired CodeBattleMatchRepository matches;

    @BeforeEach
    void setUp() {
        var db = new JdbcTemplate(dataSource);
        db.execute("CREATE TABLE users (id BIGINT PRIMARY KEY)");
        db.execute("CREATE TABLE code_battle_contest (id BIGINT PRIMARY KEY)");
        db.execute("""
                CREATE TABLE code_battle_submission
                (id BIGINT PRIMARY KEY, user_id BIGINT, contest_id BIGINT, language VARCHAR(20),
                 code TEXT, created_at TIMESTAMP)
                """);
        db.execute("""
                CREATE TABLE code_battle_match
                (id BIGINT PRIMARY KEY, user1_submission_id BIGINT, contest_id BIGINT, user1_id BIGINT,
                 user2_id BIGINT, winner_id BIGINT, ai_order BIGINT, status VARCHAR(20), log TEXT)
                """);
        db.execute("INSERT INTO users VALUES (1), (2), (3)");
        db.execute("INSERT INTO code_battle_contest VALUES (5), (6)");
        db.execute("""
                INSERT INTO code_battle_submission VALUES
                (10, 2, 5, 'CPP', 'secret code', TIMESTAMP '2026-01-01 00:00:00'),
                (11, 2, 5, 'JAVA', 'other code', TIMESTAMP '2026-01-02 00:00:00'),
                (12, 3, 5, 'CPP', 'other user', TIMESTAMP '2026-01-03 00:00:00'),
                (13, 2, 6, 'CPP', 'other contest', TIMESTAMP '2026-01-04 00:00:00')
                """);
        db.execute("""
                INSERT INTO code_battle_match VALUES
                (20, 10, 5, 2, 1, 2, 1, 'DONE', 'WIN LOSE'),
                (21, 10, 5, 2, 3, 2, 2, 'DONE', 'not AI'),
                (22, NULL, 5, 2, 1, 2, 3, 'DONE', 'unlinked'),
                (23, 11, 5, 2, 1, NULL, 4, 'QUEUED', NULL),
                (24, 10, 6, 2, 1, 2, 5, 'DONE', 'other contest')
                """);
        sqlStatements.clear();
    }

    @Test
    void projectionsFilterOwnershipAndAiWithoutSelectingCode() {
        var summaries = submissions.findSummaries(5L, 2L);
        assertThat(summaries).extracting(CodeBattleSubmissionRepository.SubmissionSummary::getSubmissionId)
                .containsExactly(11L, 10L);
        var results = matches.findAiMatchesForSubmissions(List.of(10L, 11L), 5L, 2L, 1L);
        assertThat(results).extracting(CodeBattleMatchRepository.SubmissionMatch::getMatchId)
                .containsExactly(20L, 23L);
        assertThat(sqlStatements).hasSize(2);
        assertThat(sqlStatements.get(0).toLowerCase()).doesNotMatch("(?s).*\\.code\\b.*");
    }
}
