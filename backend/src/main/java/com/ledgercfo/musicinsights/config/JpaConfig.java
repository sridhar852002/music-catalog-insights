package com.ledgercfo.musicinsights.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Enables {@code @CreatedDate} / {@code @LastModifiedDate} population on the entities.
 *
 * <p>Deliberately a separate class rather than an annotation on the application class:
 * {@code @EnableJpaAuditing} needs a populated JPA metamodel, and when it sits on the
 * {@code @SpringBootApplication} type every {@code @WebMvcTest} slice inherits it and
 * fails to start with "JPA metamodel must not be empty". Isolating it here keeps the
 * controller slice tests free of a persistence layer.
 */
@Configuration
@EnableJpaAuditing
public class JpaConfig {
}
