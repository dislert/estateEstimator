-- V101: исторические HUD FMR для демонстрации динамики аренды в dev-профиле.
INSERT INTO hud_market_data (zip_code, bedrooms, median_rent, fiscal_year, source_id) VALUES
    ('23220', 1, 950.00, 2024, 1),
    ('23220', 2, 1150.00, 2024, 1),
    ('23220', 3, 1450.00, 2024, 1),
    ('23220', 4, 1700.00, 2024, 1),
    ('23220', 1, 1000.00, 2025, 1),
    ('23220', 2, 1200.00, 2025, 1),
    ('23220', 3, 1520.00, 2025, 1),
    ('23220', 4, 1800.00, 2025, 1)
ON CONFLICT (zip_code, bedrooms, fiscal_year) DO NOTHING;
