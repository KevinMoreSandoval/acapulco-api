ALTER TABLE laboratory_analysis ADD COLUMN archived_at TIMESTAMP(6) WITH TIME ZONE;
CREATE INDEX idx_analysis_archived ON laboratory_analysis (archived_at);
