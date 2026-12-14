package com.adarksolutions.acapulco_indications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import com.adarksolutions.acapulco_indications.security.LoginRateLimiter;
import com.adarksolutions.acapulco_indications.security.LoginThrottledException;

class LoginRateLimiterTests {
    @Test
    void reservesConcurrentAttemptsBeforeAuthenticationAndResetsAtWindowBoundary() {
        Clock clock = mock(Clock.class);
        Instant start = Instant.parse("2026-11-30T12:00:00Z");
        when(clock.instant()).thenReturn(start);
        var limiter = new LoginRateLimiter(clock);
        var accepted = new AtomicInteger();
        IntStream.range(0, 30).parallel().forEach(index -> {
            try {
                limiter.acquire("account@example.com", "ip-" + index);
                accepted.incrementAndGet();
            } catch (LoginThrottledException expected) {
                // Only five reservations can succeed, even with distinct source addresses.
            }
        });
        assertThat(accepted.get()).isEqualTo(5);
        assertThatThrownBy(() -> limiter.acquire("account@example.com", "new-ip"))
                .isInstanceOf(LoginThrottledException.class);
        when(clock.instant()).thenReturn(start.plusSeconds(900));
        limiter.acquire("account@example.com", "new-ip");
    }

    @Test
    void limitsPasswordSprayingAcrossAccountsFromOneAddress() {
        var limiter = new LoginRateLimiter(Clock.systemUTC());
        for (int i = 0; i < 50; i++) limiter.acquire("account-" + i, "same-ip");
        assertThatThrownBy(() -> limiter.acquire("another-account", "same-ip"))
                .isInstanceOf(LoginThrottledException.class);
    }
}
