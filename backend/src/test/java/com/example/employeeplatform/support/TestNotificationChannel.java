package com.example.employeeplatform.support;

import com.example.employeeplatform.employee.entity.Employee;
import com.example.employeeplatform.notification.entity.NotificationType;
import com.example.employeeplatform.notification.service.NotificationChannel;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** External channel stub whose failure can be switched on to simulate delivery outages. */
public class TestNotificationChannel implements NotificationChannel {

    private static final AtomicBoolean FAIL = new AtomicBoolean(false);
    private static final AtomicInteger SENT = new AtomicInteger();

    public static void failDeliveries(boolean fail) {
        FAIL.set(fail);
    }

    public static int sentCount() {
        return SENT.get();
    }

    static void reset() {
        FAIL.set(false);
        SENT.set(0);
    }

    @Override
    public void send(Employee recipient, NotificationType type, Long requestId, String message) {
        if (FAIL.get()) {
            throw new IllegalStateException("Simulated notification gateway outage");
        }
        SENT.incrementAndGet();
    }

    @TestConfiguration
    public static class Config {
        @Bean
        TestNotificationChannel testNotificationChannel() {
            return new TestNotificationChannel();
        }
    }
}
