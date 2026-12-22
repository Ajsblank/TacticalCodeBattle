package com.asap.server.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.asap.server.service.MatchQueueStatusService;

@SpringJUnitConfig({SubmissionQueriesTest.Config.class, MatchQueueStatusService.class})
class MatchQueueStatusTransactionTest {
    @Autowired DataSource dataSource;
    @Autowired PlatformTransactionManager transactionManager;
    @Autowired MatchQueueStatusService queueStatusService;

    @BeforeEach
    void setUp() {
        JdbcTemplate db = new JdbcTemplate(dataSource);
        db.execute("CREATE TABLE IF NOT EXISTS code_battle_match (id BIGINT PRIMARY KEY, status VARCHAR(20))");
        db.update("DELETE FROM code_battle_match");
    }

    @Test
    void commitsQueuedStatusInAfterCommit() {
        JdbcTemplate db = new JdbcTemplate(dataSource);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            db.update("INSERT INTO code_battle_match VALUES (1, 'PENDING')");
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    queueStatusService.markQueued(1L);
                    assertThat(db.queryForObject("SELECT status FROM code_battle_match WHERE id = 1", String.class))
                            .isEqualTo("QUEUED");
                }
            });
        });

        assertThat(db.queryForObject("SELECT status FROM code_battle_match WHERE id = 1", String.class))
                .isEqualTo("QUEUED");
    }

    @Test
    void doesNotOverwriteCompletedMatch() {
        JdbcTemplate db = new JdbcTemplate(dataSource);
        db.update("INSERT INTO code_battle_match VALUES (1, 'DONE')");

        assertThatThrownBy(() -> queueStatusService.markQueued(1L))
                .isInstanceOf(IllegalStateException.class);
        assertThat(db.queryForObject("SELECT status FROM code_battle_match WHERE id = 1", String.class))
                .isEqualTo("DONE");
    }
}
