package com.example.employeeplatform.notification.service;

import com.example.employeeplatform.config.AppProperties;
import com.example.employeeplatform.notification.entity.NotificationOutbox;
import com.example.employeeplatform.notification.repository.NotificationOutboxRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Background delivery of outbox events (design doc 11).
 *
 * <ol>
 *   <li>Claim a batch of PENDING events (PENDING to PROCESSING) using {@code FOR UPDATE SKIP LOCKED},
 *       so several application instances never deliver the same event concurrently.</li>
 *   <li>Deliver each event in its own transaction and mark it SENT.</li>
 *   <li>On failure, increment retry_count and return it to PENDING, or mark it FAILED once the
 *       configured retry limit is reached.</li>
 * </ol>
 * Business decisions are already committed before this runs, so delivery failures never
 * affect approvals.
 */
@Service
public class OutboxProcessor {

    private static final Logger log = LoggerFactory.getLogger(OutboxProcessor.class);

    private static final String CLAIM_SQL = """
            UPDATE notification_outbox
               SET delivery_status = 'PROCESSING'
             WHERE id IN (
                   SELECT id FROM notification_outbox
                    WHERE delivery_status = 'PENDING'
                    ORDER BY created_at, id
                    LIMIT ?
                    FOR UPDATE SKIP LOCKED)
            RETURNING id
            """;

    private final NotificationOutboxRepository outboxRepository;
    private final NotificationDeliveryService deliveryService;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate tx;
    private final AppProperties properties;
    private final Clock clock;

    public OutboxProcessor(NotificationOutboxRepository outboxRepository,
                           NotificationDeliveryService deliveryService,
                           JdbcTemplate jdbcTemplate,
                           PlatformTransactionManager transactionManager,
                           AppProperties properties,
                           Clock clock) {
        this.outboxRepository = outboxRepository;
        this.deliveryService = deliveryService;
        this.jdbcTemplate = jdbcTemplate;
        this.tx = new TransactionTemplate(transactionManager);
        this.properties = properties;
        this.clock = clock;
    }

    /** @return number of events delivered successfully in this run */
    public int processBatch() {
        List<Long> claimed = tx.execute(status ->
                jdbcTemplate.queryForList(CLAIM_SQL, Long.class, properties.outbox().batchSize()));
        if (claimed == null || claimed.isEmpty()) {
            return 0;
        }
        int sent = 0;
        for (Long id : claimed) {
            if (deliverOne(id)) {
                sent++;
            }
        }
        return sent;
    }

    private boolean deliverOne(Long id) {
        try {
            tx.executeWithoutResult(status -> {
                NotificationOutbox event = outboxRepository.findById(id).orElseThrow();
                deliveryService.deliver(event);
                event.markSent(Instant.now(clock));
            });
            return true;
        } catch (RuntimeException ex) {
            log.warn("Outbox event {} delivery failed: {}", id, ex.getMessage());
            tx.executeWithoutResult(status -> outboxRepository.findById(id).ifPresent(event ->
                    event.markAttemptFailed(properties.outbox().maxRetries(), Instant.now(clock))));
            return false;
        }
    }

    /** Returns events stranded in PROCESSING (e.g. after a crash) to PENDING. */
    public int recoverStuckEvents() {
        Integer reset = tx.execute(status -> outboxRepository.resetProcessing());
        return reset == null ? 0 : reset;
    }
}
