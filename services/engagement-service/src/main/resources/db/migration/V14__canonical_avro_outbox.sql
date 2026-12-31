-- Stop old relays before upgrading. Preserve identity, revisions and the canonical transition.
ALTER TABLE outbox_events DROP COLUMN wire_format;
UPDATE outbox_events SET topic = regexp_replace(topic, '[.]avro$', '')
WHERE topic LIKE '%.avro';
DROP TABLE engagement_write_gate;

-- A contradictory pending transition requires investigation, not silent rewriting.
DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM outbox_events
        WHERE event_type = 'ReactionChangedEvent' AND status <> 'PUBLISHED'
          AND payload ? 'typeReaction'
          AND (payload->>'newTypeReaction' IS NULL OR
               payload->>'typeReaction' IS DISTINCT FROM payload->>'newTypeReaction')
    ) THEN
        RAISE EXCEPTION 'Conflicting pending reaction types in Engagement outbox';
    END IF;
END $$;

UPDATE outbox_events SET payload = payload - 'typeReaction'
WHERE event_type = 'ReactionChangedEvent' AND status <> 'PUBLISHED'
  AND payload ? 'typeReaction';
