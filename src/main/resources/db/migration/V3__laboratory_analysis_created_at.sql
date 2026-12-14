-- Existing records keep NULL because their creation date is unknown.
ALTER TABLE laboratory_analysis ADD COLUMN IF NOT EXISTS created_at TIMESTAMP(6) WITH TIME ZONE;
