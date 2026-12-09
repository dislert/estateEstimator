package com.example.estateestimator.search.service;

import com.example.estateestimator.search.dto.PageResponse;
import com.example.estateestimator.search.dto.PropertySearchItem;
import com.example.estateestimator.search.dto.PropertySearchQuery;

/** Порт чтения поиска, чтобы сервис не зависел от способа запроса к БД. */
public interface PropertySearchRepositoryPort {
    PageResponse<PropertySearchItem> search(PropertySearchQuery query);
}
