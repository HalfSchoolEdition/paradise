package com.yelf42.paradise.util;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

public class TimedCache<K, V> {

    private final Map<K, V> cache = new HashMap<>();
    private final Map<K, Long> timestamps = new HashMap<>();

    private final long lifetime;
    private final long cleanupInterval;
    private final LongSupplier currentTimeSupplier;

    private long lastCleanup;

    public TimedCache(long lifetime, long cleanupInterval, LongSupplier currentTimeSupplier) {
        this.lifetime = lifetime;
        this.cleanupInterval = cleanupInterval;
        this.currentTimeSupplier = currentTimeSupplier;

        this.lastCleanup = currentTimeSupplier.getAsLong();
    }

    public Map<K, V> getCache() {
        return cache;
    }

    public void updateTime(K key) {
        timestamps.put(key, currentTimeSupplier.getAsLong());
    }

    public void cleanup() {
        long time = this.currentTimeSupplier.getAsLong();
        if (time - lastCleanup < cleanupInterval) return;
        lastCleanup = time;

        timestamps.entrySet().removeIf(entry -> {
            if (time - entry.getValue() > lifetime) {
                cache.remove(entry.getKey());
                return true;
            }
            return false;
        });
    }
}
