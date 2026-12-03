package com.vellumhub.auth;

import com.vellumhub.auth.module.authentication.domain.port.AuthenticationAttemptStore;
import com.vellumhub.auth.module.identity.domain.model.IdentityRole;
import com.vellumhub.auth.module.identity.domain.port.FederatedIdentityRepository;
import com.vellumhub.auth.module.identity.domain.port.IdentityRepository;
import com.vellumhub.auth.module.identity.domain.port.OnboardingIdentityRepository;
import com.vellumhub.auth.module.identity.infrastructure.security.IdentityDetailsService;
import com.vellumhub.auth.poc.PocIdentityFixture;
import com.vellumhub.auth.poc.PocProtectedController;
import com.vellumhub.auth.share.identifier.UuidV7;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Real PostgreSQL/Flyway/JDBC integration. Requires Docker, never an H2 substitute. */
@Testcontainers
@SpringBootTest(properties = {
        "vellum.auth.issuer=https://auth.example.invalid",
        "vellum.client.enabled=true",
        "vellum.client.redirect-uri=https://app.example.invalid/callback",
        "vellum.client.post-logout-uri=https://app.example.invalid/",
        "vellum.poc.fixture.enabled=true"
})
class AuthPersistenceIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    private static final Path keyDir = makeKeys();

    @DynamicPropertySource
    static void configure(DynamicPropertyRegistry props) {
        props.add("spring.datasource.url", postgres::getJdbcUrl);
        props.add("spring.datasource.username", postgres::getUsername);
        props.add("spring.datasource.password", postgres::getPassword);
        props.add("vellum.auth.keys.private-key-path", () -> keyDir.resolve("private.pem").toString());
        props.add("vellum.auth.keys.public-key-path", () -> keyDir.resolve("public.pem").toString());
        props.add("vellum.auth.keys.kid", () -> "test-key-1");
    }

    @Autowired ApplicationContext context;
    @Autowired AuthenticationAttemptStore attempts;
    @Autowired JdbcTemplate jdbc;
    @Autowired RegisteredClientRepository clients;
    @Autowired IdentityRepository identities;
    @Autowired IdentityDetailsService details;
    @Autowired UuidV7 ids;
    @Autowired OnboardingIdentityRepository onboarding;
    @Autowired FederatedIdentityRepository federated;

    @Test
    void authenticationAttemptCountIsScopedToRemoteHashAndWindow() {
        String remote = "a".repeat(64);
        String otherRemote = "b".repeat(64);
        long window = 180_000;

        assertThat(attempts.recordAttempt(remote, window)).isEqualTo(1);
        assertThat(attempts.recordAttempt(remote, window)).isEqualTo(2);
        assertThat(attempts.recordAttempt(otherRemote, window)).isEqualTo(1);
        assertThat(attempts.recordAttempt(remote, window + 60_000)).isEqualTo(1);
        attempts.recordAttempt(remote, window + 180_000);

        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM auth_attempt_window WHERE window_start = ?", Long.class, window))
                .isZero();
    }

    @Test
    void defaultProfileDoesNotRegisterRegressionHarness() {
        assertThat(context.getBeansOfType(PocIdentityFixture.class)).isEmpty();
        assertThat(context.getBeansOfType(PocProtectedController.class)).isEmpty();
        assertThat(context.containsBean("pocResourceServerChain")).isFalse();
    }

    @Test
    void persistsPublicPkceClientAndCanonicalUserIdentity() {
        var client = clients.findByClientId("vellumhub-spa-poc");
        assertThat(client).isNotNull();
        assertThat(client.getClientAuthenticationMethods())
                .containsExactly(ClientAuthenticationMethod.NONE);
        assertThat(client.getAuthorizationGrantTypes())
                .containsExactly(AuthorizationGrantType.AUTHORIZATION_CODE);
        assertThat(client.getClientSettings().isRequireProofKey()).isTrue();
        assertThat(client.getClientSecret()).isNull();
        var reloaded = new JdbcRegisteredClientRepository(jdbc)
                .findByClientId("vellumhub-spa-poc");
        assertThat(reloaded.getId()).isEqualTo(client.getId());

        var id = ids.next();
        assertThat(identities.createIfAbsent(id, "Test@Example.invalid", "{noop}test-password", IdentityRole.USER)).isEqualTo(1);
        assertThat(identities.createIfAbsent(ids.next(), "test@example.invalid", "{noop}other", IdentityRole.USER)).isZero();
        assertThat(details.loadUserByUsername("TEST@example.invalid").getUsername())
                .isEqualTo(id.toString());
    }

    @Test
    void pendingIdentityCannotAuthenticateUntilConfirmedByUserService() {
        var id = ids.next();
        var email = "pending-" + id + "@example.invalid";
        assertThat(onboarding.insertPending(id, "New User", email, "{noop}test-only"))
                .isTrue();
        var detailsBefore = details.loadUserByUsername(email);
        assertThat(detailsBefore.getUsername()).isEqualTo(id.toString());
        assertThat(detailsBefore.isEnabled()).isFalse();
        assertThat(onboarding.pending(50)).anySatisfy(p -> {
            if (p.id().equals(id)) {
                assertThat(p.displayName()).isEqualTo("New User");
            }
        });
        assertThat(onboarding.activate(id)).isTrue();
        assertThat(onboarding.activate(id)).isTrue();
        assertThat(onboarding.activate(ids.next())).isFalse();
        assertThat(details.loadUserByUsername(email).isEnabled()).isTrue();
    }

    @Test
    void federationBindingsAreUniqueAndPasswordlessWithoutEmailAutoLink() {
        var id = ids.next();
        var email = "google-" + id + "@example.invalid";
        assertThat(federated.resolveOrCreate("https://accounts.google.com", "google-subject-" + id,
                email, "Google User", id)).isEqualTo(id);
        assertThat(federated.findLinked("https://accounts.google.com", "google-subject-" + id))
                .isEqualTo(id);
        assertThat(federated.state(id).active()).isFalse();
        // Nullable password does not make this account eligible for form login.
        assertThatThrownBy(() -> details.loadUserByUsername(email))
                .isInstanceOf(org.springframework.security.core.userdetails.UsernameNotFoundException.class);
        assertThatThrownBy(() -> federated.resolveOrCreate("https://accounts.google.com",
                "other-subject", email, "Other", ids.next()))
                .isInstanceOf(FederatedIdentityRepository.FederationConflictException.class);
        assertThat(federated.findLinked("https://accounts.google.com", "other-subject")).isNull();
    }

    @Test
    void springSessionSchemasExistAfterFlyway() {
        assertThat(jdbc.queryForObject("SELECT count(*) FROM SPRING_SESSION", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM SPRING_SESSION_ATTRIBUTES", Long.class)).isZero();
    }

    static Path makeKeys() {
        try {
            var generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            var pair = generator.generateKeyPair();
            var path = Files.createTempDirectory("vellumhub-auth-poc-");
            Files.writeString(path.resolve("private.pem"), pem("PRIVATE KEY", pair.getPrivate().getEncoded()));
            Files.writeString(path.resolve("public.pem"), pem("PUBLIC KEY", pair.getPublic().getEncoded()));
            return path;
        } catch (Exception exception) {
            throw new ExceptionInInitializerError(exception);
        }
    }

    private static String pem(String type, byte[] encoded) {
        return "-----BEGIN " + type + "-----\n"
            + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(encoded)
            + "\n-----END " + type + "-----\n";
    }
}
