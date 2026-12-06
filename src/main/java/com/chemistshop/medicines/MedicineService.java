package com.chemistshop.medicines;

import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class MedicineService {

    private final MedicineRepository repository;

    public MedicineService(MedicineRepository repository) {
        this.repository = repository;
    }

    public Flux<Medicine> search(String shopId, String query) {
        return repository.search(shopId, query == null ? "" : query.trim());
    }

    public Mono<Medicine> create(String shopId, MedicineInput input) {
        return repository.save(Medicine.create(shopId, input, Instant.now()));
    }

    public Mono<Medicine> update(String shopId, UUID id, MedicineInput input) {
        return repository.findByIdAndShopId(id, shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(medicine -> medicine.updateFrom(input, Instant.now()))
                .flatMap(repository::save);
    }

    public Mono<Medicine> setMinimumStockQuantity(String shopId, UUID id, int quantity) {
        if (quantity < 0) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Minimum stock quantity cannot be negative."));
        }
        return repository.findByIdAndShopId(id, shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .map(medicine -> medicine.withMinimumStockQuantity(quantity, Instant.now()))
                .flatMap(repository::save);
    }
}
