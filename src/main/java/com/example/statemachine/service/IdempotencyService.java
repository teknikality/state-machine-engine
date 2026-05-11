package com.example.statemachine.service;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

@Component
public class IdempotencyService {

    public record CachedResponse(String fingerprint, int status, Object body) {
    }

    private final Map<String, CachedResponse> cache = new ConcurrentHashMap<>();
    private final Map<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public CachedResponse executeIdempotent(String key,
                                            String fingerprint,
                                            Supplier<CachedResponse> operation) {
        ReentrantLock lock = locks.computeIfAbsent(key, k -> new ReentrantLock());
        lock.lock();
        try {
            CachedResponse cached = cache.get(key);
            if (cached != null) {
                if (!Objects.equals(cached.fingerprint(), fingerprint)) {
                    throw new IdempotencyConflictException(
                            "Idempotency-Key '" + key
                                    + "' was previously used with a different request body");
                }
                return cached;
            }
            CachedResponse result = operation.get();
            cache.put(key, result);
            return result;
        } finally {
            lock.unlock();
        }
    }
}
