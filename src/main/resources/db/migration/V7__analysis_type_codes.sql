-- Stable domain identifiers; presentation stays in the frontend.
ALTER TABLE analysis_types ADD COLUMN code VARCHAR(40);

UPDATE analysis_types SET code = 'HEMATOLOGY' WHERE id = (SELECT MIN(id) FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = 'hematologia');
UPDATE analysis_types SET code = 'BIOCHEMISTRY' WHERE id = (SELECT MIN(id) FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = 'bioquimica');
UPDATE analysis_types SET code = 'IMMUNOLOGY_SEROLOGY' WHERE id = (SELECT MIN(id) FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = 'inmunologia y serologia');
UPDATE analysis_types SET code = 'MICROBIOLOGY' WHERE id = (SELECT MIN(id) FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = 'microbiologia');
UPDATE analysis_types SET code = 'PARASITOLOGY' WHERE id = (SELECT MIN(id) FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = 'parasitologia');
UPDATE analysis_types SET code = 'URINALYSIS' WHERE id = (SELECT MIN(id) FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = 'uroanalisis');
UPDATE analysis_types SET code = 'COAGULATION' WHERE id = (SELECT MIN(id) FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = 'coagulacion');

CREATE UNIQUE INDEX uq_analysis_type_code ON analysis_types(code);
