package com.vellumhub.engagement_service.module.reading_diary.domain.model;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.Note;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.NoteType;
import java.time.Instant;
import java.util.UUID;

public record NoteDraft(NoteType type, Integer page, String text, Instant readAt) {
    public NoteDraft {
        if (type == null || text == null || text.isBlank() || text.length() > 2000) {
            throw new InvalidDiaryInput("Expected a note type and 1 to 2000 characters");
        }
        text = text.strip();
    }

    public Note create(int pages, Instant now) {
        if (readAt != null && readAt.isAfter(now)) {
            throw new InvalidDiaryInput("Reading time cannot be in the future");
        }
        return checked(UUID.randomUUID(), pages, readAt == null ? now : readAt);
    }

    public Note edit(UUID noteId, int pages) {
        requireUnchangedTime();
        return checked(noteId, pages, null);
    }

    public void requireUnchangedTime() {
        if (readAt != null) {
            throw new InvalidDiaryInput("A note's reading time cannot be edited");
        }
    }

    private Note checked(UUID id, int pages, Instant time) {
        if (page != null && (page < 0 || page > pages)) {
            throw new InvalidDiaryInput("Page outside book bounds");
        }
        return new Note(id, type, page, text, time);
    }
}
