package com.example.estateestimator.analytics.repository;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;

import org.springframework.stereotype.Repository;

import com.example.estateestimator.analytics.entity.MarketHistory;

/**
 * Динамическая выборка истории: optional-фильтры через JPQL с join fetch source,
 * чтобы не ловить ошибку PostgreSQL на null-параметрах в "(:param is null or ...)".
 */
@Repository
public class MarketHistoryRepository {

    @PersistenceContext
    private EntityManager entityManager;

    public List<MarketHistory> search(String territoryLevel, String zipCode, String regionCode,
                                      String metricName, LocalDate fromDate, LocalDate toDate) {
        StringBuilder jpql = new StringBuilder(
                "select m from MarketHistory m join fetch m.source where 1 = 1");
        Map<String, Object> params = new LinkedHashMap<>();

        if (territoryLevel != null) {
            jpql.append(" and m.territoryLevel = :territoryLevel");
            params.put("territoryLevel", territoryLevel);
        }
        if (zipCode != null) {
            jpql.append(" and m.zipCode = :zipCode");
            params.put("zipCode", zipCode);
        }
        if (regionCode != null) {
            jpql.append(" and m.regionCode = :regionCode");
            params.put("regionCode", regionCode);
        }
        if (metricName != null) {
            jpql.append(" and m.metricName = :metricName");
            params.put("metricName", metricName);
        }
        if (fromDate != null) {
            jpql.append(" and m.periodDate >= :fromDate");
            params.put("fromDate", fromDate);
        }
        if (toDate != null) {
            jpql.append(" and m.periodDate <= :toDate");
            params.put("toDate", toDate);
        }
        jpql.append(" order by m.metricName asc, m.periodDate asc");

        TypedQuery<MarketHistory> query = entityManager.createQuery(jpql.toString(), MarketHistory.class);
        params.forEach(query::setParameter);
        return query.getResultList();
    }
}
