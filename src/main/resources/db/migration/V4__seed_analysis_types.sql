-- Preserve existing IDs and names; match case, surrounding spaces and accents.
INSERT INTO analysis_types (name, description)
SELECT 'Hematología', NULL
WHERE NOT EXISTS (SELECT 1 FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Hematología'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO analysis_types (name, description)
SELECT 'Bioquímica', NULL
WHERE NOT EXISTS (SELECT 1 FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Bioquímica'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO analysis_types (name, description)
SELECT 'Inmunología y serología', NULL
WHERE NOT EXISTS (SELECT 1 FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Inmunología y serología'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO analysis_types (name, description)
SELECT 'Microbiología', NULL
WHERE NOT EXISTS (SELECT 1 FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Microbiología'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO analysis_types (name, description)
SELECT 'Parasitología', NULL
WHERE NOT EXISTS (SELECT 1 FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Parasitología'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO analysis_types (name, description)
SELECT 'Uroanálisis', NULL
WHERE NOT EXISTS (SELECT 1 FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Uroanálisis'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO analysis_types (name, description)
SELECT 'Coagulación', NULL
WHERE NOT EXISTS (SELECT 1 FROM analysis_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Coagulación'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

