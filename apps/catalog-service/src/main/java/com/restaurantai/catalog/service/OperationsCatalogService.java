package com.restaurantai.catalog.service;

import com.restaurantai.catalog.domain.DeliveryZoneEntity;
import com.restaurantai.catalog.domain.RestaurantHourEntity;
import com.restaurantai.catalog.dto.CatalogDtos.CreateDeliveryZoneRequest;
import com.restaurantai.catalog.dto.CatalogDtos.DeliveryZoneResponse;
import com.restaurantai.catalog.dto.CatalogDtos.RestaurantHourItemRequest;
import com.restaurantai.catalog.dto.CatalogDtos.RestaurantHourResponse;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateDeliveryZoneRequest;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateRestaurantHoursRequest;
import com.restaurantai.catalog.exception.CatalogException;
import com.restaurantai.catalog.repository.DeliveryZoneRepository;
import com.restaurantai.catalog.repository.RestaurantHourRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OperationsCatalogService {

  private final RestaurantHourRepository hourRepository;
  private final DeliveryZoneRepository zoneRepository;

  public OperationsCatalogService(
      RestaurantHourRepository hourRepository, DeliveryZoneRepository zoneRepository) {
    this.hourRepository = hourRepository;
    this.zoneRepository = zoneRepository;
  }

  @Transactional(readOnly = true)
  public List<RestaurantHourResponse> listHours(UUID restaurantId) {
    return hourRepository.findByRestaurantIdOrderByWeekdayAsc(restaurantId).stream()
        .map(this::toHourResponse)
        .toList();
  }

  @Transactional
  public List<RestaurantHourResponse> upsertHours(
      UUID restaurantId, UpdateRestaurantHoursRequest request) {
    for (RestaurantHourItemRequest item : request.hours()) {
      RestaurantHourEntity entity =
          hourRepository
              .findByRestaurantIdAndWeekday(restaurantId, item.weekday())
              .orElseGet(
                  () ->
                      new RestaurantHourEntity(
                          null,
                          restaurantId,
                          item.weekday(),
                          item.opensAt(),
                          item.closesAt(),
                          item.closed()));

      entity.setOpensAt(item.closed() ? null : item.opensAt());
      entity.setClosesAt(item.closed() ? null : item.closesAt());
      entity.setClosed(item.closed());
      hourRepository.save(entity);
    }

    return listHours(restaurantId);
  }

  @Transactional(readOnly = true)
  public List<DeliveryZoneResponse> listDeliveryZones(UUID restaurantId) {
    return zoneRepository.findByRestaurantIdOrderByNameAsc(restaurantId).stream()
        .map(this::toZoneResponse)
        .toList();
  }

  @Transactional
  public DeliveryZoneResponse createDeliveryZone(
      UUID restaurantId, CreateDeliveryZoneRequest request) {
    DeliveryZoneEntity saved =
        zoneRepository.save(
            new DeliveryZoneEntity(
                null,
                restaurantId,
                request.name().trim(),
                request.fee(),
                request.active() != null ? request.active() : true,
                request.coverage()));
    return toZoneResponse(saved);
  }

  @Transactional
  public DeliveryZoneResponse updateDeliveryZone(
      UUID restaurantId, UUID zoneId, UpdateDeliveryZoneRequest request) {
    DeliveryZoneEntity zone =
        zoneRepository
            .findByIdAndRestaurantId(zoneId, restaurantId)
            .orElseThrow(
                () ->
                    new CatalogException(
                        HttpStatus.NOT_FOUND, "DELIVERY_ZONE_NOT_FOUND", "Delivery zone not found"));

    if (request.name() != null && !request.name().isBlank()) {
      zone.setName(request.name().trim());
    }
    if (request.fee() != null) {
      zone.setFee(request.fee());
    }
    if (request.active() != null) {
      zone.setActive(request.active());
    }
    if (request.coverage() != null) {
      zone.setCoverage(request.coverage());
    }

    return toZoneResponse(zoneRepository.save(zone));
  }

  public RestaurantHourResponse toHourResponse(RestaurantHourEntity entity) {
    return new RestaurantHourResponse(
        entity.getId(),
        entity.getWeekday(),
        entity.getOpensAt(),
        entity.getClosesAt(),
        entity.isClosed());
  }

  public DeliveryZoneResponse toZoneResponse(DeliveryZoneEntity entity) {
    return new DeliveryZoneResponse(
        entity.getId(),
        entity.getRestaurantId(),
        entity.getName(),
        entity.getFee(),
        entity.isActive(),
        entity.getCoverage());
  }
}
