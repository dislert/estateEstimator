package com.example.estateestimator.admin.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.example.estateestimator.admin.dto.HudImportResponse;
import com.example.estateestimator.admin.exception.HudImportException;
import com.example.estateestimator.admin.exception.InvalidHudCsvException;
import com.example.estateestimator.rental.entity.DataSource;
import com.example.estateestimator.rental.repository.DataSourceRepository;

@Service
public class HudImportService {

    private static final Logger log = LoggerFactory.getLogger(HudImportService.class);
    private static final String HUD_SOURCE_CODE = "HUD_FMR";

    private final HudCsvParser parser;
    private final JdbcTemplate jdbc;
    private final DataSourceRepository dataSources;

    public HudImportService(HudCsvParser parser, JdbcTemplate jdbc, DataSourceRepository dataSources) {
        this.parser = parser;
        this.jdbc = jdbc;
        this.dataSources = dataSources;
    }

    @Transactional
    public HudImportResponse importCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidHudCsvException("CSV file is required",
                    java.util.Map.of("file", "CSV file is required"));
        }

        HudCsvParser.Result parsed;
        try {
            parsed = parser.parse(new String(file.getBytes(), StandardCharsets.UTF_8));
        } catch (IOException e) {
            log.error("Failed to read HUD CSV", e);
            throw new HudImportException("Failed to read HUD CSV", e);
        }
        if (!parsed.errors().isEmpty()) {
            log.warn("HUD CSV import rejected: {} validation error(s)", parsed.errors().size());
            throw new InvalidHudCsvException(
                    "HUD CSV contains validation errors", parsed.errors());
        }

        DataSource source = dataSources.findByCode(HUD_SOURCE_CODE)
                .orElseThrow(() -> new HudImportException("HUD_FMR data source is not configured", null));

        List<String> existingKeys = jdbc.queryForList(
                "select zip_code || '|' || bedrooms || '|' || fiscal_year from hud_market_data",
                String.class);
        Set<String> existing = new HashSet<>(existingKeys);

        int inserted = 0;
        int updated = 0;
        for (HudCsvParser.Row row : parsed.rows()) {
            if (existing.contains(key(row))) {
                updated++;
            } else {
                inserted++;
            }
        }

        try {
            jdbc.batchUpdate("""
                            insert into hud_market_data
                                (zip_code, bedrooms, median_rent, fiscal_year, source_id, loaded_at)
                            values (?, ?, ?, ?, ?, now())
                            on conflict (zip_code, bedrooms, fiscal_year)
                            do update set
                                median_rent = excluded.median_rent,
                                source_id = excluded.source_id,
                                loaded_at = now()
                            """,
                    parsed.rows(),
                    500,
                    (ps, row) -> {
                        ps.setString(1, row.zipCode());
                        ps.setInt(2, row.bedrooms());
                        ps.setBigDecimal(3, row.medianRent());
                        ps.setInt(4, row.fiscalYear());
                        ps.setInt(5, source.getId());
                    });
            jdbc.update("update data_sources set last_loaded_at = now() where code = ?", HUD_SOURCE_CODE);
        } catch (DataAccessException e) {
            log.error("Failed to persist HUD CSV", e);
            throw new HudImportException("Failed to persist HUD data", e);
        }

        List<Integer> fiscalYears = parsed.rows().stream()
                .map(HudCsvParser.Row::fiscalYear)
                .distinct()
                .sorted(Comparator.naturalOrder())
                .toList();
        log.info("HUD CSV imported: processed={}, inserted={}, updated={}, fiscalYears={}",
                parsed.rows().size(), inserted, updated, fiscalYears);
        return new HudImportResponse(
                parsed.rows().size(),
                inserted,
                updated,
                HUD_SOURCE_CODE,
                fiscalYears,
                LocalDateTime.now());
    }

    private static String key(HudCsvParser.Row row) {
        return row.zipCode() + "|" + row.bedrooms() + "|" + row.fiscalYear();
    }
}
