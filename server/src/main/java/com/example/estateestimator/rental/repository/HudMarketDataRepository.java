package com.example.estateestimator.rental.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.example.estateestimator.rental.entity.HudMarketData;

public interface HudMarketDataRepository extends JpaRepository<HudMarketData, UUID> {

    /** Последний доступный фискальный год для ZIP-кода и все ставки по спальням. */
    @EntityGraph(attributePaths = "source")
    @Query("""
            select h from HudMarketData h
            where h.zipCode = :zipCode
              and h.source.code = 'HUD_FMR'
              and h.fiscalYear = (
                  select max(h2.fiscalYear) from HudMarketData h2
                  where h2.zipCode = :zipCode and h2.source.code = 'HUD_FMR'
              )
            order by h.bedrooms asc
            """)
    List<HudMarketData> findLatestByZipCode(@Param("zipCode") String zipCode);

    /** Вся доступная история HUD по ZIP-коду для построения динамики. */
    @EntityGraph(attributePaths = "source")
    @Query("""
            select h from HudMarketData h
            where h.zipCode = :zipCode
              and h.source.code = 'HUD_FMR'
            order by h.fiscalYear asc, h.bedrooms asc
            """)
    List<HudMarketData> findAllByZipCode(@Param("zipCode") String zipCode);
}
