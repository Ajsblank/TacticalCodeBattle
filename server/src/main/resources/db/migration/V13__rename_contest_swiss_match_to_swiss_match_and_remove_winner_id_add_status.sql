ALTER TABLE contest_swiss_match RENAME TO swiss_match;
ALTER TABLE swiss_round DROP COLUMN winner_id;
ALTER TABLE swiss_match ADD COLUMN status VARCHAR(20) DEFAULT 'PENDING';