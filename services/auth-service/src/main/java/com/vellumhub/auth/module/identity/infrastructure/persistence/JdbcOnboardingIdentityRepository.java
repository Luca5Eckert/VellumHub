package com.vellumhub.auth.module.identity.infrastructure.persistence;

import com.vellumhub.auth.module.identity.domain.port.OnboardingIdentityRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Each call is its own local JDBC transaction. Never hold a DB lock over network I/O. */
@Repository
public class JdbcOnboardingIdentityRepository implements OnboardingIdentityRepository {
    private final JdbcTemplate jdbc;

    public JdbcOnboardingIdentityRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean insertPending(UUID id, String name, String email, String encodedPassword) {
        return jdbc.update("""
                INSERT INTO auth_identity
                    (id, display_name, login, password_hash, role, active, provisioning_state)
                VALUES (?, ?, ?, ?, 'USER', false, 'PENDING_PROFILE')
                ON CONFLICT DO NOTHING
                """, id, name, email, encodedPassword) == 1;
    }

    @Override
    public boolean activate(UUID id) {
        int updated = jdbc.update("""
                UPDATE auth_identity SET active = true, provisioning_state = 'ACTIVE'
                WHERE id = ? AND provisioning_state = 'PENDING_PROFILE'
                """, id);
        if (updated == 1) {
            return true;
        }
        // The reconciler can finish provisioning before the registration request reaches this update.
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM auth_identity
                    WHERE id = ? AND active = true AND provisioning_state = 'ACTIVE'
                )
                """, Boolean.class, id));
    }

    @Override
    public List<PendingIdentity> pending(int limit) {
        return jdbc.query("""
                SELECT id, display_name, login FROM auth_identity
                WHERE provisioning_state = 'PENDING_PROFILE'
                ORDER BY created_at, id LIMIT ?
                """, (rs, row) -> new PendingIdentity(
                        rs.getObject("id", UUID.class),
                        rs.getString("display_name"), rs.getString("login")), limit);
    }
}
