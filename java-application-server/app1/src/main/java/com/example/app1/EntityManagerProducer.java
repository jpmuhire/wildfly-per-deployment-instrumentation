package com.example.app1;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

/**
 * CDI producer that makes the JPA EntityManager injectable via @Inject.
 * The persistence unit "app1PU" is defined in persistence.xml and backed
 * by WildFly's ExampleDS (H2 in-memory).
 */
@ApplicationScoped
public class EntityManagerProducer {

    @PersistenceContext(unitName = "app1PU")
    private EntityManager em;

    @Produces
    public EntityManager getEntityManager() {
        return em;
    }
}
