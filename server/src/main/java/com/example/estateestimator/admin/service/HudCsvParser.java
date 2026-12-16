package com.example.estateestimator.admin.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * Разбирает HUD CSV. Поддерживает заголовки zip_code / zip / zipcode,
 * bedrooms / br, median_rent / rent / fmr, fiscal_year / year / fy.
 */
@Component
public class HudCsvParser {

    public record Row(String zipCode, int bedrooms, BigDecimal medianRent, int fiscalYear, int lineNumber) {}

    public record Result(List<Row> rows, Map<String, String> errors) {}

    private static final Map<String, String> ALIASES = Map.ofEntries(
            Map.entry("zip_code", "zip_code"),
            Map.entry("zipcode", "zip_code"),
            Map.entry("zip", "zip_code"),
            Map.entry("postal_code", "zip_code"),
            Map.entry("postalcode", "zip_code"),
            Map.entry("bedrooms", "bedrooms"),
            Map.entry("bedroom", "bedrooms"),
            Map.entry("br", "bedrooms"),
            Map.entry("bedroom_count", "bedrooms"),
            Map.entry("bdrm", "bedrooms"),
            Map.entry("median_rent", "median_rent"),
            Map.entry("rent", "median_rent"),
            Map.entry("fmr", "median_rent"),
            Map.entry("fair_market_rent", "median_rent"),
            Map.entry("rent_amount", "median_rent"),
            Map.entry("monthly_rent", "median_rent"),
            Map.entry("fiscal_year", "fiscal_year"),
            Map.entry("year", "fiscal_year"),
            Map.entry("fy", "fiscal_year")
    );

    public Result parse(String content) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (content == null || content.isBlank()) {
            return invalid("CSV file is empty");
        }
        String normalized = content.startsWith("\uFEFF") ? content.substring(1) : content;
        String[] lines = normalized.split("\\r?\\n", -1);

        int headerLine = -1;
        List<String> header = null;
        for (int i = 0; i < lines.length; i++) {
            if (!lines[i].isBlank()) {
                headerLine = i;
                try {
                    header = parseLine(lines[i]);
                } catch (IllegalArgumentException e) {
                    return invalid("Header: " + e.getMessage());
                }
                break;
            }
        }
        if (header == null) {
            return invalid("CSV header is missing");
        }

        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String raw = normalizeHeader(header.get(i));
            String canonical = ALIASES.get(raw);
            if (canonical != null) {
                columns.put(canonical, i);
            }
        }
        List<String> missing = new ArrayList<>();
        for (String required : List.of("zip_code", "bedrooms", "median_rent", "fiscal_year")) {
            if (!columns.containsKey(required)) {
                missing.add(required);
            }
        }
        if (!missing.isEmpty()) {
            return invalid("CSV header is missing columns: " + String.join(", ", missing));
        }

        int maxIndex = columns.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        List<Row> rows = new ArrayList<>();
        Map<String, Integer> keys = new HashMap<>();

        for (int i = headerLine + 1; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank()) {
                continue;
            }
            int lineNumber = i + 1;
            List<String> fields;
            try {
                fields = parseLine(line);
            } catch (IllegalArgumentException e) {
                addError(errors, lineNumber, e.getMessage());
                continue;
            }
            if (fields.size() <= maxIndex) {
                addError(errors, lineNumber, "expected at least " + (maxIndex + 1) + " columns");
                continue;
            }

            List<String> rowErrors = new ArrayList<>();
            String zipCode = value(fields, columns.get("zip_code")).trim();
            if (zipCode.isEmpty()) {
                rowErrors.add("zip_code is required");
            } else if (zipCode.length() > 20) {
                rowErrors.add("zip_code must not exceed 20 characters");
            }

            Integer bedrooms = parseBedrooms(value(fields, columns.get("bedrooms")), rowErrors);
            BigDecimal medianRent = parseRent(value(fields, columns.get("median_rent")), rowErrors);
            Integer fiscalYear = parseFiscalYear(value(fields, columns.get("fiscal_year")), rowErrors);

            if (rowErrors.isEmpty()) {
                String key = zipCode + "|" + bedrooms + "|" + fiscalYear;
                if (keys.putIfAbsent(key, lineNumber) != null) {
                    rowErrors.add("duplicate row for zip_code/bedrooms/fiscal_year (first at line "
                            + keys.get(key) + ")");
                }
            }
            if (rowErrors.isEmpty()) {
                rows.add(new Row(zipCode, bedrooms, medianRent, fiscalYear, lineNumber));
            } else {
                addError(errors, lineNumber, String.join("; ", rowErrors));
            }
        }

        if (rows.isEmpty() && errors.isEmpty()) {
            errors.put("file", "CSV has no data rows");
        }
        return new Result(rows, errors);
    }

    private static Integer parseBedrooms(String raw, List<String> errors) {
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1 || value > 4) {
                errors.add("bedrooms must be between 1 and 4");
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            errors.add("bedrooms must be an integer");
            return null;
        }
    }

    private static BigDecimal parseRent(String raw, List<String> errors) {
        String cleaned = raw.trim()
                .replace("$", "")
                .replace(",", "")
                .replace(" ", "");
        if (cleaned.isEmpty()) {
            errors.add("median_rent is required");
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(cleaned).setScale(2, RoundingMode.HALF_UP);
            if (value.signum() <= 0) {
                errors.add("median_rent must be positive");
                return null;
            }
            if (value.compareTo(new BigDecimal("99999999.99")) > 0) {
                errors.add("median_rent is too large");
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            errors.add("median_rent must be a number");
            return null;
        }
    }

    private static Integer parseFiscalYear(String raw, List<String> errors) {
        try {
            int value = Integer.parseInt(raw.trim());
            if (value < 1900 || value > 2100) {
                errors.add("fiscal_year must be between 1900 and 2100");
                return null;
            }
            return value;
        } catch (NumberFormatException e) {
            errors.add("fiscal_year must be an integer");
            return null;
        }
    }

    private static String value(List<String> fields, Integer index) {
        return fields.get(index);
    }

    private static String normalizeHeader(String value) {
        return value.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
    }

    private static List<String> parseLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (quoted) {
            throw new IllegalArgumentException("unterminated quoted field");
        }
        fields.add(current.toString());
        return fields;
    }

    private static void addError(Map<String, String> errors, int lineNumber, String message) {
        errors.merge("row " + lineNumber, message, (a, b) -> a + "; " + b);
    }

    private static Result invalid(String message) {
        return new Result(List.of(), Map.of("file", message));
    }
}
