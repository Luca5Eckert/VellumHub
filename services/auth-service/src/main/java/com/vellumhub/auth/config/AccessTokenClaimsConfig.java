package com.vellumhub.auth.config;

import com.vellumhub.auth.module.identity.domain.port.IdentityRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

@Configuration(proxyBeanMethods = false)
class AccessTokenClaimsConfig {
    @Bean
    OAuth2TokenCustomizer<JwtEncodingContext> accessTokenClaims(
            IdentityRepository identities,
            @Value("${vellum.auth.api-audience:api://vellumhub}") String audience) {
        return context -> {
            if (!OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
                return; // OIDC ID tokens keep their own typ/aud semantics.
            }
            if (!AuthorizationGrantType.AUTHORIZATION_CODE
                    .equals(context.getAuthorizationGrantType())) {
                throw new OAuth2AuthenticationException("unauthorized_client");
            }
            String subject = context.getPrincipal().getName();
            // Fail closed if a non-UUID principal reaches token issuance.
            UUID identityId = UUID.fromString(subject);
            var identity = identities.findById(identityId)
                    .filter(IdentityRepository.Identity::active)
                    .orElseThrow(() -> new OAuth2AuthenticationException("invalid_grant"));
            context.getJwsHeader().type("at+jwt");
            context.getClaims()
                    .subject(subject)
                    .audience(new ArrayList<>(List.of(audience)))
                    .id(UUID.randomUUID().toString())
                    .claim("client_id", context.getRegisteredClient().getClientId())
                    .claim("grant_type", "authorization_code")
                    .claim("roles", new ArrayList<>(List.of(identity.role().name())));
        };
    }
}
