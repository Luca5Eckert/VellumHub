package com.vellumhub.engagement_service.module.rating.application;

import com.vellumhub.engagement_service.module.reading_diary.infrastructure.CatalogReadingAccess;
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
    private final CatalogReadingAccess catalog;
    private final ReadingRatings ratings;

    public ReadingRatingController(CatalogReadingAccess catalog, ReadingRatings ratings) {
        this.catalog = catalog;
        this.ratings = ratings;
    }

    public record ReadingReviewRequest(@NotNull @Min(0) @Max(5) Integer stars, @Size(max=1000) String review) {}

    @GetMapping
    @SecurityRequirement(name="oauth2",scopes={"engagement:read","catalog:personal:read"})
    @Operation(summary="Read a personal reading rating", tags="Reading Ratings")
    public ResponseEntity<ReadingRatings.Review> readingRating(@PathVariable UUID readingId,
            @RequestParam UUID bookId, @AuthenticationPrincipal Jwt jwt) {
        catalog.ownedHistory(bookId,readingId,jwt.getTokenValue());
        return ratings.find(JwtAccessToken.userId(jwt),bookId,readingId).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PutMapping
    @SecurityRequirement(name="oauth2",scopes={"engagement:write","catalog:personal:read"})
    @Operation(summary="Save a personal reading rating", tags="Reading Ratings")
    public ReadingRatings.Review saveReadingRating(@PathVariable UUID readingId, @RequestParam UUID bookId,
            @Valid @RequestBody ReadingReviewRequest request, @AuthenticationPrincipal Jwt jwt) {
        var history = catalog.ownedHistory(bookId,readingId,jwt.getTokenValue());
        var review = new ReadingRatings.Review(request.stars(),request.review() == null ? "" : request.review());
        ratings.save(JwtAccessToken.userId(jwt),bookId,readingId,history,review);
        return review;
    }
}
