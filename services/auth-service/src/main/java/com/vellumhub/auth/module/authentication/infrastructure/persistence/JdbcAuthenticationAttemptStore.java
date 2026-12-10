package com.vellumhub.auth.module.authentication.infrastructure.persistence;

import com.vellumhub.auth.module.authentication.domain.port.AuthenticationAttemptStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAuthenticationAttemptStore implements AuthenticationAttemptStore {
    private static final long RETENTION_MILLIS = 120_000;

    private final JdbcTemplate jdbc;

    public JdbcAuthenticationAttemptStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Integer recordAttempt(String remoteHash, long windowStart) {
        jdbc.update("DELETE FROM auth_attempt_window WHERE window_start < ?", windowStart - RETENTION_MILLIS);
        return jdbc.queryForObject("""
                INSERT INTO auth_attempt_window (remote_hash, window_start, attempts) VALUES (?, ?, 1)
                ON CONFLICT (remote_hash, window_start)
                DO UPDATE SET attempts = LEAST(auth_attempt_window.attempts + 1, 1000000)
                RETURNING attempts
                """, Integer.class, remoteHash, windowStart);
    }
}
