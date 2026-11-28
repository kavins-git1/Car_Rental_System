package com.carrental.security;

import com.carrental.exception.ApiException;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class RequestLimits {
    private record Window(long minute, int count) {}
    private final ConcurrentHashMap<String, Window> attempts = new ConcurrentHashMap<>();

    public void check(String key, int limit) {
        long minute = System.currentTimeMillis() / Duration.ofMinutes(1).toMillis();
        if (attempts.size() > 1000) attempts.entrySet().removeIf(entry -> entry.getValue().minute() < minute);
        if (attempts.size() > 20_000) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Try again in a minute");
        var window = attempts.compute(key, (ignored, previous) ->
            new Window(minute, previous == null || previous.minute() != minute ? 1 : previous.count() + 1));
        if (window.count() > limit) throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Try again in a minute");
    }
}
