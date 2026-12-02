package com.vellumhub.auth.module.identity.presentation.controller;

import com.vellumhub.auth.module.identity.application.use_case.LinkGoogleIdentityUseCase;
import com.vellumhub.auth.module.identity.application.use_case.LinkGoogleIdentityUseCase.LinkForbiddenException;
import com.vellumhub.auth.module.identity.domain.port.FederatedIdentityRepository.FederationConflictException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Link only after proving a local password and a fresh nonce-bound, signed Google ID Token.
 * The challenge and link POSTs are session-authenticated and CSRF-protected by Spring Security.
 */
@RestController
@RequestMapping("/v1/identity/google")
@ConditionalOnProperty(name = "vellum.google.enabled", havingValue = "true")
public class GoogleIdentityLinkController {
    private final LinkGoogleIdentityUseCase linkIdentity;

    public GoogleIdentityLinkController(LinkGoogleIdentityUseCase linkIdentity) {
        this.linkIdentity = linkIdentity;
    }

    @PostMapping("/link/challenge")
    public ResponseEntity<Map<String, String>> challenge(
            @RequestBody PasswordProof proof, Authentication authentication, HttpServletRequest request) {
        UUID userId = localUserId(authentication);
        String nonce = linkIdentity.challenge(userId, proof.currentPassword(),
                () -> request.getSession(true).getId());
        return ResponseEntity.ok(Map.of("nonce", nonce));
    }

    @PostMapping("/link")
    public ResponseEntity<Void> link(@RequestBody GoogleIdTokenProof proof,
            Authentication authentication, HttpServletRequest request) {
        UUID userId = localUserId(authentication);
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw new LinkForbiddenException();
        }
        linkIdentity.link(userId, session.getId(), proof.idToken());
        return ResponseEntity.noContent().build();
    }

    private UUID localUserId(Authentication authentication) {
        if (!(authentication instanceof UsernamePasswordAuthenticationToken)
                || !authentication.isAuthenticated()) {
            throw new LinkForbiddenException();
        }
        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException exception) {
            throw new LinkForbiddenException();
        }
    }

    @ExceptionHandler(LinkForbiddenException.class)
    ResponseEntity<Void> forbidden() { return ResponseEntity.status(HttpStatus.FORBIDDEN).build(); }

    @ExceptionHandler(FederationConflictException.class)
    ResponseEntity<Void> conflict() { return ResponseEntity.status(HttpStatus.CONFLICT).build(); }

    public record PasswordProof(String currentPassword) { }
    public record GoogleIdTokenProof(String idToken) { }
}
