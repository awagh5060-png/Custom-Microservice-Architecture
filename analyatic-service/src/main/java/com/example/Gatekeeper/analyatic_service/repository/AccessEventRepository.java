package com.example.Gatekeeper.analyatic_service.repository;

import com.example.Gatekeeper.analyatic_service.model.AccessEvent;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AccessEventRepository extends MongoRepository<AccessEvent, String> {
}
