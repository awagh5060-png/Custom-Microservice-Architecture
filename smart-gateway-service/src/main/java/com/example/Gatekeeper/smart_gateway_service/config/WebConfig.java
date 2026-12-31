package com.example.Gatekeeper.smart_gateway_service.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.boot.webmvc.autoconfigure.WebMvcRegistrations;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.servlet.HandlerExecutionChain;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

@Configuration
public class WebConfig {

    // CORS is the target service's decision, so preflight requests are proxied like any other.
    @Bean
    public WebMvcRegistrations corsPassThrough() {
        return new WebMvcRegistrations() {
            @Override
            public RequestMappingHandlerMapping getRequestMappingHandlerMapping() {
                return new RequestMappingHandlerMapping() {
                    @Override
                    protected HandlerExecutionChain getCorsHandlerExecutionChain(
                            HttpServletRequest request, HandlerExecutionChain chain, CorsConfiguration config) {
                        return chain;
                    }
                };
            }
        };
    }
}
