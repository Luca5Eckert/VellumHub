-- A legacy snapshot cannot be silently assigned a new checkpoint. Drain it first.
ALTER TABLE user_preference_outbox ALTER COLUMN avro_revision SET NOT NULL;
