package com.example.estateestimator.admin.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.estateestimator.admin.dto.AdminPropertyResponse;
import com.example.estateestimator.admin.exception.InvalidAdminOperationException;
import com.example.estateestimator.property.dto.PropertyResponse;
import com.example.estateestimator.property.entity.Property;
import com.example.estateestimator.property.entity.PropertyLocation;
import com.example.estateestimator.property.entity.PropertyPhoto;
import com.example.estateestimator.property.entity.PropertyStatus;
import com.example.estateestimator.property.exception.PropertyNotFoundException;
import com.example.estateestimator.property.repository.PropertyLocationRepository;
import com.example.estateestimator.property.repository.PropertyPhotoRepository;
import com.example.estateestimator.property.repository.PropertyRepository;

@Service
public class AdminPropertyService {

    private static final Logger log = LoggerFactory.getLogger(AdminPropertyService.class);

    private final PropertyRepository properties;
    private final PropertyLocationRepository locations;
    private final PropertyPhotoRepository photos;
    private final JdbcTemplate jdbc;

    public AdminPropertyService(PropertyRepository properties, PropertyLocationRepository locations,
                                PropertyPhotoRepository photos, JdbcTemplate jdbc) {
        this.properties = properties;
        this.locations = locations;
        this.photos = photos;
        this.jdbc = jdbc;
    }

    /** Список объявлений для модерации с поиском по названию/городу/ZIP/email владельца. */
    @Transactional(readOnly = true)
    public List<AdminPropertyResponse> list(String query, String statusFilter) {
        StringBuilder sql = new StringBuilder("""
                select p.id, p.title, p.status, p.price, p.currency, p.property_type,
                       p.area, p.rooms, p.bedrooms, p.owner_id, u.email as owner_email,
                       l.city, l.zip_code,
                       (select ph.file_url
                          from photos ph
                         where ph.property_id = p.id
                         order by ph.sort_order asc, ph.created_at asc
                         limit 1) as photo_url,
                       p.created_at, p.updated_at
                  from properties p
                  join users u on u.id = p.owner_id
                  join locations l on l.property_id = p.id
                 where 1 = 1
                """);
        List<Object> args = new ArrayList<>();

        String status = statusFilter == null ? null : statusFilter.trim();
        if (status != null && !status.isEmpty()) {
            PropertyStatus parsed;
            try {
                parsed = PropertyStatus.fromValue(status);
            } catch (IllegalArgumentException e) {
                throw new InvalidAdminOperationException(
                        "Unknown property status. Allowed: draft, published, archived");
            }
            sql.append(" and p.status = ?");
            args.add(parsed.value());
        }

        String q = query == null ? null : query.trim().toLowerCase(Locale.ROOT);
        if (q != null && !q.isEmpty()) {
            String like = "%" + q + "%";
            sql.append("""
                     and (lower(p.title) like ?
                          or lower(l.city) like ?
                          or lower(l.zip_code) like ?
                          or lower(u.email) like ?)
                    """);
            args.add(like);
            args.add(like);
            args.add(like);
            args.add(like);
        }
        sql.append(" order by p.updated_at desc, p.id asc");

        return jdbc.query(sql.toString(), (rs, rowNum) -> new AdminPropertyResponse(
                UUID.fromString(rs.getString("id")),
                rs.getString("title"),
                PropertyStatus.fromValue(rs.getString("status")),
                rs.getBigDecimal("price"),
                rs.getString("currency"),
                rs.getString("property_type"),
                rs.getBigDecimal("area"),
                rs.getInt("rooms"),
                rs.getInt("bedrooms"),
                UUID.fromString(rs.getString("owner_id")),
                rs.getString("owner_email"),
                rs.getString("city"),
                rs.getString("zip_code"),
                rs.getString("photo_url"),
                rs.getTimestamp("created_at").toLocalDateTime(),
                rs.getTimestamp("updated_at").toLocalDateTime()), args.toArray());
    }

    @Transactional
    public PropertyResponse unpublish(UUID propertyId, UUID adminId) {
        Property property = properties.findById(propertyId)
                .orElseThrow(PropertyNotFoundException::new);
        if (property.getStatus() != PropertyStatus.ARCHIVED) {
            property.changeStatus(PropertyStatus.ARCHIVED);
            properties.saveAndFlush(property);
        }
        PropertyLocation location = locations.findById(propertyId)
                .orElseThrow(() -> new IllegalStateException("Property location is missing"));
        List<PropertyPhoto> propertyPhotos =
                photos.findByPropertyIdOrderBySortOrderAscCreatedAtAsc(propertyId);
        log.info("Admin {} unpublished property {}", adminId, propertyId);
        return PropertyResponse.from(property, location, propertyPhotos);
    }
}
