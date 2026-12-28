ALTER TABLE contest_swiss_session RENAME TO swiss_session;
ALTER TABLE swiss_session ADD COLUMN total_rounds INT NOT NULL DEFAULT 0;
ALTER TABLE swiss_session ADD COLUMN swiss_participants_snapshot JSONB NOT NULL DEFAULT '[]';
ALTER TABLE swiss_session ADD COLUMN current_round INT NOT NULL DEFAULT 0;