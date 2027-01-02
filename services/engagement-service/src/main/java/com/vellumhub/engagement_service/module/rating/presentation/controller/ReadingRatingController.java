package com.vellumhub.engagement_service.module.rating.presentation.controller;

import com.vellumhub.engagement_service.module.rating.application.handler.ReadingRatingHandler;
import com.vellumhub.engagement_service.module.rating.domain.model.Review;
import com.vellumhub.security.jwt.JwtAccessToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController
@RequestMapping("/readings/{readingId}/rating")
public class ReadingRatingController {
    private final ReadingRatingHandler ratings;

    public ReadingRatingController(ReadingRatingHandler ratings) {
        this.ratings = ratings;
    }

    public record ReadingReviewRequest(@NotNull @Min(0) @Max(5) Integer stars, @Size(max = 1000) String review) {}

    @GetMapping
    @SecurityRequirement(name = "oauth2", scopes = {"engagement:read", "catalog:personal:read"})
    @Operation(summary = "Read a personal reading rating", tags = "Reading Ratings")
    public ResponseEntity<Review> readingRating(@PathVariable UUID readingId,
            @RequestParam UUID bookId, @AuthenticationPrincipal Jwt jwt) {
        return ratings.find(JwtAccessToken.userId(jwt), bookId, readingId, jwt.getTokenValue())
                .map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping
    @SecurityRequirement(name = "oauth2", scopes = {"engagement:write", "catalog:personal:read"})
    @Operation(summary = "Save a personal reading rating", tags = "Reading Ratings")
    public Review saveReadingRating(@PathVariable UUID readingId, @RequestParam UUID bookId,
            @Valid @RequestBody ReadingReviewRequest request, @AuthenticationPrincipal Jwt jwt) {
        return ratings.save(JwtAccessToken.userId(jwt), bookId, readingId, jwt.getTokenValue(),
                request.stars(), request.review());
    }
}
