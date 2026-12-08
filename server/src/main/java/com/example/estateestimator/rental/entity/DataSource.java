package com.example.estateestimator.rental.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Источник аналитических данных (HUD FMR, FHFA HPI и т.п.). */
@Entity
@Table(name = "data_sources")
public class DataSource {

    @Id
    private Integer id;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 50)
    private String license;

    protected DataSource() {
        // для JPA
    }

    public DataSource(Integer id, String code, String name, String license) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.license = license;
    }

    public Integer getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getLicense() {
        return license;
    }
}
