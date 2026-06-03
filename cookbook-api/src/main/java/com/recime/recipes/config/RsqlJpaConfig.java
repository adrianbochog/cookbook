package com.recime.recipes.config;

import io.github.perplexhub.rsql.RSQLJPASupport;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * Registers the JPA EntityManager with the RSQL library.
 *
 * RSQLJPASupport's constructor populates RSQLVisitorBase.entityManagerMap,
 * which the static toSpecification() method reads at query time. Spring Boot 3
 * drops spring.factories auto-configuration, so we wire this bean manually.
 */
@Configuration
public class RsqlJpaConfig {

    @PersistenceContext
    private EntityManager entityManager;

    @Bean
    public RSQLJPASupport rsqlJPASupport() {
        return new RSQLJPASupport(Map.of("", entityManager));
    }
}
