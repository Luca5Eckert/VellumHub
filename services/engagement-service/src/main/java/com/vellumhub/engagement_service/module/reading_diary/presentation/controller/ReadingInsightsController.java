package com.vellumhub.engagement_service.module.reading_diary.presentation.controller;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingInsights.*;
import com.vellumhub.engagement_service.module.reading_diary.application.use_case.GetReadingActivityUseCase;
import com.vellumhub.engagement_service.module.reading_diary.application.use_case.GetReadingStatsUseCase;
import com.vellumhub.security.jwt.JwtAccessToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.*;
import java.util.*;

@RestController
@RequestMapping("/me")
@SecurityRequirement(name = "oauth2", scopes = "engagement:read")
public class ReadingInsightsController {
    private final GetReadingActivityUseCase activity;
    private final GetReadingStatsUseCase stats;

    public ReadingInsightsController(GetReadingActivityUseCase activity, GetReadingStatsUseCase stats) {
        this.activity = activity;
        this.stats = stats;
    }

    @GetMapping("/reading-activity")
    @Operation(summary = "List private reading activity", tags = "Reading Insights")
    public Activity readingActivity(@RequestParam LocalDate from, @RequestParam LocalDate to,
                                    @RequestParam String tz, @RequestParam(required = false) String type,
                                    @RequestParam(required = false) UUID bookId,
                                    @RequestParam(required = false) String cursor,
                                    @RequestParam(defaultValue = "20") int limit, @AuthenticationPrincipal Jwt jwt) {
        return activity.execute(new GetReadingActivityUseCase.Query(
                JwtAccessToken.userId(jwt), from, to, tz, type, bookId, cursor, limit));
    }

    @GetMapping("/reading-stats")
    @Operation(summary = "Summarize private reading activity", tags = "Reading Insights")
    public Stats readingStats(@RequestParam String period, @RequestParam LocalDate date, @RequestParam String tz,
                              @AuthenticationPrincipal Jwt jwt) {
        return stats.execute(JwtAccessToken.userId(jwt), period, date, tz);
    }
}
