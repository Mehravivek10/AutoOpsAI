ALTER TABLE metrics
    ALTER COLUMN metadata TYPE TEXT
    USING metadata::text;
