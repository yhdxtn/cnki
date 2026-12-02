package com.academic.platform.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ModelCallLog {
    private static final Logger LOGGER = LoggerFactory.getLogger(ModelCallLog.class);
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;

    public ModelCallLog(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        this.transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setTimeout(3);
    }

    public void record(String model, String operation, String errorCode, long durationMs) {
        try {
            transaction.executeWithoutResult(status -> jdbc.update("""
                INSERT INTO model_call_log (model, operation, status, error_code, duration_ms)
                VALUES (?, ?, ?, ?, ?)
                """, model, operation, errorCode == null ? "SUCCEEDED" : "FAILED", errorCode, durationMs));
        } catch (RuntimeException failure) {
            LOGGER.warn("Failed to persist model call metadata ({})", failure.getClass().getSimpleName());
        }
    }
}
