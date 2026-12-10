package com.vellumhub.auth.module.identity.application.use_case;

import com.vellumhub.auth.module.identity.domain.port.GoogleLinkChallengeRepository;
import com.vellumhub.auth.module.identity.domain.port.IdentityRepository;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

@Service
@ConditionalOnProperty(name = "vellum.google.enabled", havingValue = "true")
public class LinkGoogleIdentityUseCase {
    private static final String GOOGLE_ISSUER = "https://accounts.google.com";
    private static final Duration CHALLENGE_TTL = Duration.ofMinutes(5);
    private final IdentityRepository identities;
    private final JwtDecoder googleTokens;
    private final PasswordEncoder passwords;
    private final String googleClientId;
    private final GoogleLinkChallengeRepository challenges;
    private final SecureRandom random = new SecureRandom();
    private final Clock clock = Clock.systemUTC();

    public LinkGoogleIdentityUseCase(IdentityRepository identities,
            @Qualifier("googleIdTokenDecoder") JwtDecoder googleTokens,
            PasswordEncoder passwords,
            @Value("${spring.security.oauth2.client.registration.google.client-id}") String googleClientId,
            GoogleLinkChallengeRepository challenges) {
        this.identities = identities;
        this.googleTokens = googleTokens;
        this.passwords = passwords;
        this.googleClientId = googleClientId;
        this.challenges = challenges;
    }

    public String challenge(UUID userId, String currentPassword, Supplier<String> sessionId) {
        var identity = identities.findById(userId).filter(IdentityRepository.Identity::active)
                .orElseThrow(LinkForbiddenException::new);
        if (identity.passwordHash() == null || currentPassword == null
                || !passwords.matches(currentPassword, identity.passwordHash())) {
            throw new LinkForbiddenException();
        }
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        challenges.issue(sessionId.get(), userId, nonce, clock.instant().plus(CHALLENGE_TTL));
        return nonce;
    }

    public void link(UUID userId, String sessionId, String idToken) {
        String nonce = challenges.consume(sessionId, userId);
        if (nonce == null || idToken == null || idToken.isBlank()) {
            throw new LinkForbiddenException();
        }
        try {
            Jwt token = googleTokens.decode(idToken);
            var audience = token.getAudience();
            var issuer = token.getIssuer();
            if (audience == null || !audience.contains(googleClientId)
                    || !nonce.equals(token.getClaimAsString("nonce"))
                    || issuer == null || !GOOGLE_ISSUER.equals(issuer.toString())
                    || !Boolean.TRUE.equals(token.getClaim("email_verified"))) {
                throw new LinkForbiddenException();
            }
            String subject = token.getSubject();
            if (subject == null || subject.isBlank() || subject.length() > 255) {
                throw new LinkForbiddenException();
            }
            identities.findById(userId).filter(IdentityRepository.Identity::active)
                    .orElseThrow(LinkForbiddenException::new);
            identities.linkVerifiedGoogle(userId, GOOGLE_ISSUER, subject);
        } catch (JwtException | IllegalArgumentException exception) {
            throw new LinkForbiddenException();
        }
    }

    public static class LinkForbiddenException extends RuntimeException {}
}
