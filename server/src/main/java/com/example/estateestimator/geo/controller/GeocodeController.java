package com.example.estateestimator.geo.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.estateestimator.geo.dto.GeocodeSuggestion;
import com.example.estateestimator.geo.exception.GeocodeNotFoundException;
import com.example.estateestimator.geo.service.PhotonGeocodingService;

/**
 * Серверный прокси Photon. Клиент не обращается к photon.komoot.io напрямую,
 * поэтому внешние таймауты, ошибки и User-Agent контролируются на backend.
 */
@RestController
@RequestMapping("/api/v1/geo")
public class GeocodeController {

    private final PhotonGeocodingService geocoding;

    public GeocodeController(PhotonGeocodingService geocoding) {
        this.geocoding = geocoding;
    }

    /** Автодополнение адреса. */
    @GetMapping("/search")
    public List<GeocodeSuggestion> search(
            @RequestParam("q") String query,
            @RequestParam(defaultValue = "5") int limit,
            @RequestParam(defaultValue = "en") String lang) {
        return geocoding.search(query, limit, lang);
    }

    /** Определение адреса по координатам, например для установки маркера на карте. */
    @GetMapping("/reverse")
    public GeocodeSuggestion reverse(
            @RequestParam double lat,
            @RequestParam double lon,
            @RequestParam(defaultValue = "en") String lang) {
        return geocoding.reverse(lat, lon, lang)
                .orElseThrow(GeocodeNotFoundException::new);
    }
}
