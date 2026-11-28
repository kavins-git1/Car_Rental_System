package com.carrental.repository;

import com.carrental.exception.ApiException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;

@Repository
public class Store {
    private final EntityManager entityManager;
    public Store(EntityManager entityManager) { this.entityManager = entityManager; }

    public <T> T get(Class<T> type, long id) {
        return require(entityManager.find(type, id));
    }

    public <T> T lock(Class<T> type, long id) {
        return require(entityManager.find(type, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public void add(Object entity) { entityManager.persist(entity); }
    public void remove(Object entity) { entityManager.remove(entity); }
    public void flush() { entityManager.flush(); }

    public <T> List<T> list(Class<T> type, String jpql, Map<String, ?> parameters, int offset, int size) {
        var query = entityManager.createQuery(jpql, type);
        parameters.forEach(query::setParameter);
        return query.setFirstResult(offset).setMaxResults(size).getResultList();
    }

    public <T> Optional<T> first(Class<T> type, String jpql, Map<String, ?> parameters) {
        return list(type, jpql, parameters, 0, 1).stream().findFirst();
    }

    public long count(String jpql, Map<String, ?> parameters) {
        var query = entityManager.createQuery(jpql, Long.class);
        parameters.forEach(query::setParameter);
        return query.getSingleResult();
    }

    private static <T> T require(T value) {
        if (value == null) throw ApiException.missing();
        return value;
    }
}
