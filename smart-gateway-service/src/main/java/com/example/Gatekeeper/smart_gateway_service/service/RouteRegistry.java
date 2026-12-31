package com.example.Gatekeeper.smart_gateway_service.service;

import com.example.Gatekeeper.smart_gateway_service.dto.GatewayRoute;
import com.example.Gatekeeper.smart_gateway_service.model.CompiledRoute;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Service;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class RouteRegistry {

    private static final Logger log = LoggerFactory.getLogger(RouteRegistry.class);

    private final AtomicReference<List<CompiledRoute>> routes = new AtomicReference<>(List.of());

    public void replaceAll(List<GatewayRoute> gatewayRoutes) {
        List<CompiledRoute> compiled = new ArrayList<>();
        for (GatewayRoute route : gatewayRoutes) {
            try {
                compiled.add(new CompiledRoute(route,
                        PathPatternParser.defaultInstance.parse(route.getPathPattern())));
            } catch (IllegalArgumentException exception) {
                // one bad route must not stop the others from loading
                log.warn("Skipping route {} with invalid path pattern", route.getRouteId(), exception);
            }
        }
        // most specific pattern first
        compiled.sort(Comparator.comparing(CompiledRoute::pattern, PathPattern.SPECIFICITY_COMPARATOR));
        routes.set(List.copyOf(compiled));
    }

    public Optional<CompiledRoute> find(String requestPath) {
        PathContainer path = PathContainer.parsePath(requestPath);
        return routes.get().stream().filter(route -> route.pattern().matches(path)).findFirst();
    }
}
