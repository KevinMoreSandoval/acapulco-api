-- Preserve existing IDs and names; match case, surrounding spaces and accents.
INSERT INTO sample_types (name, description)
SELECT 'Sangre total', NULL
WHERE NOT EXISTS (SELECT 1 FROM sample_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Sangre total'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO sample_types (name, description)
SELECT 'Suero', NULL
WHERE NOT EXISTS (SELECT 1 FROM sample_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Suero'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO sample_types (name, description)
SELECT 'Plasma', NULL
WHERE NOT EXISTS (SELECT 1 FROM sample_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Plasma'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO sample_types (name, description)
SELECT 'Orina', NULL
WHERE NOT EXISTS (SELECT 1 FROM sample_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Orina'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO sample_types (name, description)
SELECT 'Heces', NULL
WHERE NOT EXISTS (SELECT 1 FROM sample_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Heces'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO sample_types (name, description)
SELECT 'Saliva', NULL
WHERE NOT EXISTS (SELECT 1 FROM sample_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Saliva'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO sample_types (name, description)
SELECT 'Esputo', NULL
WHERE NOT EXISTS (SELECT 1 FROM sample_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Esputo'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

INSERT INTO sample_types (name, description)
SELECT 'Hisopado', NULL
WHERE NOT EXISTS (SELECT 1 FROM sample_types WHERE LOWER(TRANSLATE(TRIM(name), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')) = LOWER(TRANSLATE(TRIM('Hisopado'), 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun')));

