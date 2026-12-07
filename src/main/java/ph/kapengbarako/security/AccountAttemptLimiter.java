package ph.kapengbarako.security;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
public class AccountAttemptLimiter {
    private static final long WINDOW_MS = Duration.ofMinutes(15).toMillis();
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public void check(String action, String clientKey, int limit) {
        Window window = current(action, clientKey);
        if (window.failures() >= limit) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
            "Too many attempts. Please wait 15 minutes and try again.");
    }

    public void failure(String action, String clientKey) {
        recordAttempt(action, clientKey);
    }

    public void recordAttempt(String action, String clientKey) {
        String key = key(action, clientKey);
        long now = System.currentTimeMillis();
        windows.compute(key, (ignored, prior) -> prior == null || now - prior.startedAt() >= WINDOW_MS
            ? new Window(now, 1) : new Window(prior.startedAt(), prior.failures() + 1));
    }

    public void success(String action, String clientKey) { windows.remove(key(action, clientKey)); }

    private Window current(String action, String clientKey) {
        String key = key(action, clientKey);
        long now = System.currentTimeMillis();
        return windows.compute(key, (ignored, prior) -> prior == null || now - prior.startedAt() >= WINDOW_MS
            ? new Window(now, 0) : prior);
    }

    private static String key(String action, String clientKey) {
        return action + ":" + (clientKey == null || clientKey.isBlank() ? "unknown" : clientKey.trim());
    }

    private record Window(long startedAt, int failures) {}
}
