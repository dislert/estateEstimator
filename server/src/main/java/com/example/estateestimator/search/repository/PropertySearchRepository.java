package com.example.estateestimator.search.repository;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;

import org.springframework.stereotype.Repository;

import com.example.estateestimator.search.dto.PageResponse;
import com.example.estateestimator.search.dto.PropertySearchItem;
import com.example.estateestimator.search.dto.PropertySearchQuery;
import com.example.estateestimator.search.service.PropertySearchRepositoryPort;

/**
 * Read-model поиска на native SQL: PostGIS-фильтр и динамическая сортировка
 * невозможны через обычные derived-запросы Spring Data.
 */
@Repository
public class PropertySearchRepository implements PropertySearchRepositoryPort {

    private static final String FROM = " from properties p join locations l on l.property_id = p.id";
    private static final String GEO_REFERENCE =
            "ST_SetSRID(ST_MakePoint(:longitude, :latitude), 4326)::geography";

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public PageResponse<PropertySearchItem> search(PropertySearchQuery request) {
        List<String> conditions = new ArrayList<>();
        Map<String, Object> params = new LinkedHashMap<>();

        conditions.add("p.status = 'published'");

        if (request.country() != null) {
            conditions.add("l.country = :country");
            params.put("country", request.country());
        }
        if (request.region() != null) {
            conditions.add("lower(l.region) = lower(:region)");
            params.put("region", request.region());
        }
        if (request.city() != null) {
            conditions.add("lower(l.city) like lower(:city)");
            params.put("city", "%" + request.city() + "%");
        }
        if (request.zipCode() != null) {
            conditions.add("l.zip_code = :zipCode");
            params.put("zipCode", request.zipCode());
        }
        if (request.propertyType() != null) {
            conditions.add("p.property_type = :propertyType");
            params.put("propertyType", request.propertyType());
        }
        if (request.currency() != null) {
            conditions.add("p.currency = :currency");
            params.put("currency", request.currency());
        }
        if (request.minPrice() != null) {
            conditions.add("p.price >= :minPrice");
            params.put("minPrice", request.minPrice());
        }
        if (request.maxPrice() != null) {
            conditions.add("p.price <= :maxPrice");
            params.put("maxPrice", request.maxPrice());
        }
        if (request.minArea() != null) {
            conditions.add("p.area >= :minArea");
            params.put("minArea", request.minArea());
        }
        if (request.maxArea() != null) {
            conditions.add("p.area <= :maxArea");
            params.put("maxArea", request.maxArea());
        }
        if (request.minRooms() != null) {
            conditions.add("p.rooms >= :minRooms");
            params.put("minRooms", request.minRooms());
        }
        if (request.maxRooms() != null) {
            conditions.add("p.rooms <= :maxRooms");
            params.put("maxRooms", request.maxRooms());
        }
        if (request.minBedrooms() != null) {
            conditions.add("p.bedrooms >= :minBedrooms");
            params.put("minBedrooms", request.minBedrooms());
        }
        if (request.maxBedrooms() != null) {
            conditions.add("p.bedrooms <= :maxBedrooms");
            params.put("maxBedrooms", request.maxBedrooms());
        }

        boolean hasGeo = request.hasGeoFilter();
        if (hasGeo) {
            conditions.add("ST_DWithin(l.location, " + GEO_REFERENCE + ", :radiusMeters)");
            params.put("latitude", request.latitude());
            params.put("longitude", request.longitude());
            params.put("radiusMeters", request.radiusKm() * 1000.0);
        }

        String where = " where " + String.join(" and ", conditions);
        String distanceSelect = hasGeo
                ? "ST_Distance(l.location, " + GEO_REFERENCE + ") as distance_meters"
                : "cast(null as double precision) as distance_meters";
        String photoSelect = """
                (select ph.file_url
                   from photos ph
                  where ph.property_id = p.id
                  order by ph.sort_order asc, ph.created_at asc
                  limit 1) as photo_url""";

        String select = """
                select p.id as id,
                       p.title as title,
                       p.price as price,
                       p.currency as currency,
                       p.property_type as property_type,
                       p.area as area,
                       p.rooms as rooms,
                       p.bedrooms as bedrooms,
                       p.created_at as created_at,
                       l.country as country,
                       l.region as region,
                       l.city as city,
                       l.zip_code as zip_code,
                       l.latitude as latitude,
                       l.longitude as longitude,
                       %s,
                       %s
                """.formatted(distanceSelect, photoSelect);

        String orderBy = request.sort().sql(hasGeo) + ", p.id asc";

        Query dataQuery = entityManager.createNativeQuery(
                select + FROM + where + " order by " + orderBy, Tuple.class);
        params.forEach(dataQuery::setParameter);
        dataQuery.setFirstResult(request.page() * request.size());
        dataQuery.setMaxResults(request.size());

        @SuppressWarnings("unchecked")
        List<Tuple> rows = dataQuery.getResultList();
        List<PropertySearchItem> content = rows.stream()
                .map(PropertySearchRepository::map)
                .toList();

        Query countQuery = entityManager.createNativeQuery("select count(*)" + FROM + where);
        params.forEach(countQuery::setParameter);
        long total = ((Number) countQuery.getSingleResult()).longValue();

        return PageResponse.of(content, request.page(), request.size(), total);
    }

    private static PropertySearchItem map(Tuple tuple) {
        return new PropertySearchItem(
                asUuid(tuple.get("id")),
                asString(tuple.get("title")),
                asBigDecimal(tuple.get("price")),
                asString(tuple.get("currency")),
                asString(tuple.get("property_type")),
                asBigDecimal(tuple.get("area")),
                asInteger(tuple.get("rooms")),
                asInteger(tuple.get("bedrooms")),
                asString(tuple.get("country")),
                asString(tuple.get("region")),
                asString(tuple.get("city")),
                asString(tuple.get("zip_code")),
                asBigDecimal(tuple.get("latitude")),
                asBigDecimal(tuple.get("longitude")),
                asDouble(tuple.get("distance_meters")),
                asLocalDateTime(tuple.get("created_at")),
                asString(tuple.get("photo_url")));
    }

    private static UUID asUuid(Object value) {
        if (value instanceof UUID uuid) {
            return uuid;
        }
        return value == null ? null : UUID.fromString(value.toString());
    }

    private static String asString(Object value) {
        return value == null ? null : value.toString();
    }

    private static BigDecimal asBigDecimal(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof BigDecimal decimal ? decimal : new BigDecimal(value.toString());
    }

    private static Integer asInteger(Object value) {
        return value == null ? null : ((Number) value).intValue();
    }

    private static Double asDouble(Object value) {
        return value == null ? null : ((Number) value).doubleValue();
    }

    private static LocalDateTime asLocalDateTime(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof LocalDateTime dateTime) {
            return dateTime;
        }
        if (value instanceof Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof OffsetDateTime dateTime) {
            return dateTime.toLocalDateTime();
        }
        return LocalDateTime.parse(value.toString());
    }
}
