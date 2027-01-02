package com.vellumhub.engagement_service.module.reading_diary.application.use_case;

import com.vellumhub.engagement_service.module.reading_diary.domain.model.NoteDraft;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.NoteNotFound;
import com.vellumhub.engagement_service.module.reading_diary.domain.model.ReadingDiary.Note;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.DiaryRepository;
import com.vellumhub.engagement_service.module.reading_diary.domain.port.ReadingAccess;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.UUID;

@Service
public class ManageReadingNotesUseCase {
    private final DiaryRepository diary;
    private final ReadingAccess catalog;

    public ManageReadingNotesUseCase(DiaryRepository diary, ReadingAccess catalog) {
        this.diary = diary;
        this.catalog = catalog;
    }

    public Note create(UUID user, UUID reading, String token, NoteDraft draft) {
        int pages = catalog.pageCount(reading, token);
        return diary.create(user, reading, draft.create(pages, Instant.now()));
    }

    public Note edit(UUID user, UUID reading, UUID note, String token, NoteDraft draft) {
        draft.requireUnchangedTime();
        int pages = catalog.pageCount(reading, token);
        return diary.update(user, reading, draft.edit(note, pages)).orElseThrow(NoteNotFound::new);
    }

    public void delete(UUID user, UUID reading, UUID note) {
        if (!diary.delete(user, reading, note)) {
            throw new NoteNotFound();
        }
    }
}
