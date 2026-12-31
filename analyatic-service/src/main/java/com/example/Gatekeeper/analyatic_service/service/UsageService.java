package com.example.Gatekeeper.analyatic_service.service;

import com.example.Gatekeeper.analyatic_service.model.AccessEvent;
import com.example.Gatekeeper.analyatic_service.responseDto.RouteUsage;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.ConditionalOperators;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

import static org.springframework.data.mongodb.core.aggregation.Aggregation.group;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.match;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.newAggregation;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.project;
import static org.springframework.data.mongodb.core.aggregation.Aggregation.sort;

@Service
public class UsageService {

    private final MongoTemplate mongoTemplate;

    public UsageService(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    // Totals are computed from the stored events, so a repeated message cannot be counted twice.
    public List<RouteUsage> usage(long organizationId, Instant from, Instant to) {
        var aggregation = newAggregation(AccessEvent.class,
                match(Criteria.where("organizationId").is(organizationId)
                        .and("occurredAt").gte(from).lt(to)),
                group("routeId")
                        .count().as("totalRequests")
                        .sum(ConditionalOperators.when(Criteria.where("status").gte(400)).then(1).otherwise(0))
                        .as("errorCount")
                        .avg("durationMs").as("averageDurationMs"),
                project("totalRequests", "errorCount", "averageDurationMs").and("_id").as("routeId"),
                sort(Sort.Direction.ASC, "routeId"));
        return mongoTemplate.aggregate(aggregation, RouteUsage.class).getMappedResults();
    }
}
