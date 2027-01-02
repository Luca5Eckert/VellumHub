package com.vellumhub.engagement_service.module.reading_diary.presentation.controller;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.Entries;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.Note;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.NoteType;
import com.vellumhub.engagement_service.module.reading_diary.application.use_case.ListDiaryEntriesUseCase;
import com.vellumhub.engagement_service.module.reading_diary.application.use_case.ManageReadingNotesUseCase;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.NoteDraft;
import com.vellumhub.security.jwt.JwtAccessToken;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/readings")
@Tag(name = "Reading Diary")
public class ReadingDiaryController {
    private final ListDiaryEntriesUseCase entries;
    private final ManageReadingNotesUseCase notes;

    public ReadingDiaryController(ListDiaryEntriesUseCase entries, ManageReadingNotesUseCase notes) {
        this.entries = entries;
        this.notes = notes;
    }

    @GetMapping("/{readingId}/entries")
    @SecurityRequirement(name = "oauth2", scopes = {"engagement:read", "catalog:personal:read"})
    @Operation(summary = "List private reading diary entries")
    public Entries listEntries(@PathVariable UUID readingId, @RequestParam(required = false) String cursor,
                               @RequestParam(defaultValue = "20") int limit, @AuthenticationPrincipal Jwt jwt) {
        return entries.execute(JwtAccessToken.userId(jwt), readingId, jwt.getTokenValue(), cursor, limit);
    }

    @PostMapping("/{readingId}/notes")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirement(name = "oauth2", scopes = {"engagement:write", "catalog:personal:read"})
    @Operation(summary = "Create a private reading note or quote")
    public Note createNote(@PathVariable UUID readingId, @Valid @RequestBody NoteRequest request,
                           @AuthenticationPrincipal Jwt jwt) {
        return notes.create(JwtAccessToken.userId(jwt), readingId, jwt.getTokenValue(),
                new NoteDraft(request.type(), request.page(), request.text(), request.readAt()));
    }

    @PatchMapping("/{readingId}/notes/{noteId}")
    @SecurityRequirement(name = "oauth2", scopes = {"engagement:write", "catalog:personal:read"})
    @Operation(summary = "Edit a private reading note or quote")
    public Note editNote(@PathVariable UUID readingId, @PathVariable UUID noteId,
                         @Valid @RequestBody EditNoteRequest request, @AuthenticationPrincipal Jwt jwt) {
        return notes.edit(JwtAccessToken.userId(jwt), readingId, noteId, jwt.getTokenValue(),
                new NoteDraft(request.type(), request.page(), request.text(), request.readAt()));
    }

    @DeleteMapping("/{readingId}/notes/{noteId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @SecurityRequirement(name = "oauth2", scopes = {"engagement:write"})
    @Operation(summary = "Delete a private reading note or quote")
    public void deleteNote(@PathVariable UUID readingId, @PathVariable UUID noteId, @AuthenticationPrincipal Jwt jwt) {
        notes.delete(JwtAccessToken.userId(jwt), readingId, noteId);
    }

    public record EditNoteRequest(@NotNull NoteType type, @PositiveOrZero Integer page,
                                  @NotBlank @Size(max = 2000) String text, @Schema(hidden = true) Instant readAt) {}

    public record NoteRequest(@NotNull NoteType type, @PositiveOrZero Integer page,
                              @NotBlank @Size(max = 2000) String text, Instant readAt) {}
}
