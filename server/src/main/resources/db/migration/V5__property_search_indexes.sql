-- V5: геопоиск объявлений и индексы для фильтров/сортировок.
-- География строится из координат locations и индексируется GIST.
ALTER TABLE locations
    ADD COLUMN location geography(Point, 4326)
    GENERATED ALWAYS AS (
        ST_SetSRID(
            ST_MakePoint(longitude::double precision, latitude::double precision),
            4326
        )::geography
    ) STORED;

CREATE INDEX idx_locations_location ON locations USING GIST (location);
CREATE INDEX idx_locations_city_lower ON locations (lower(city));
CREATE INDEX idx_locations_region_lower ON locations (lower(region));
CREATE INDEX idx_locations_country ON locations (country);

CREATE INDEX idx_properties_status_type_price ON properties (status, property_type, price);
CREATE INDEX idx_properties_status_area ON properties (status, area);
CREATE INDEX idx_properties_status_rooms_bedrooms ON properties (status, rooms, bedrooms);
CREATE INDEX idx_properties_status_created_at ON properties (status, created_at DESC);
