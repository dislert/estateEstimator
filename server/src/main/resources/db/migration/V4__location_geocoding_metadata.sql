-- V4: метаданные геокодирования адреса объявления.
-- normalized_address заполняется из выбранной подсказки Photon или собирается при ручном вводе.
ALTER TABLE locations
    ADD COLUMN normalized_address TEXT,
    ADD COLUMN district VARCHAR(100),
    ADD COLUMN geocoding_source VARCHAR(50);
