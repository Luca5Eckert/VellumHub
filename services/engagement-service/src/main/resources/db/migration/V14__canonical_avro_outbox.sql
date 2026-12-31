-- Stop old relays before upgrading. Preserve event IDs, payloads and revisions.
ALTER TABLE outbox_events DROP COLUMN wire_format;
UPDATE outbox_events SET topic = regexp_replace(topic, '[.]avro$', '')
WHERE topic LIKE '%.avro';
DROP TABLE engagement_write_gate;
