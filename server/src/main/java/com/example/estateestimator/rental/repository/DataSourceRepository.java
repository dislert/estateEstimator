package com.example.estateestimator.rental.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.example.estateestimator.rental.entity.DataSource;

public interface DataSourceRepository extends JpaRepository<DataSource, Integer> {

    Optional<DataSource> findByCode(String code);
}
