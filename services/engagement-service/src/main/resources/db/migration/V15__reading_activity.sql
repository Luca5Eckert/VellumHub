ALTER TABLE book_snapshot ADD COLUMN genres TEXT;
CREATE INDEX idx_reading_activity ON reading_session_entries
    (user_id, (COALESCE(read_at, timestamp)) DESC, id DESC);
CREATE INDEX idx_note_activity ON reading_note (user_id, read_at DESC, id DESC);

CREATE VIEW reading_activity AS
SELECT e.user_id, e.reading_session_id AS reading_id, e.book_snapshot_book_id AS book_id,
       'p:' || e.id AS id, e.type, e.page_read AS page, e.page_delta AS delta,
       NULL::text AS note_text, COALESCE(e.read_at,e.timestamp) AS at_time
FROM reading_session_entries e
UNION ALL
SELECT n.user_id, n.reading_id, b.book_snapshot_book_id, 'n:' || n.id, n.type, n.page,
       NULL::integer, n.note_text, n.read_at
FROM reading_note n
LEFT JOIN LATERAL (
    SELECT book_snapshot_book_id FROM reading_session_entries
    WHERE user_id=n.user_id AND reading_session_id=n.reading_id
    ORDER BY id LIMIT 1
) b ON true;
