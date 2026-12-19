package com.example.employeeplatform.notification.repository;

import com.example.employeeplatform.notification.entity.DeliveryStatus;
import com.example.employeeplatform.notification.entity.NotificationOutbox;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationOutboxRepository extends JpaRepository<NotificationOutbox, Long> {

    List<NotificationOutbox> findByDeliveryStatusOrderByCreatedAtAsc(DeliveryStatus status);

    long countByDeliveryStatus(DeliveryStatus status);

    /** True when an undelivered reminder for this request already sits in the outbox. */
    @Query(value = """
            select count(*) > 0 from notification_outbox
            where event_type = 'PENDING_REMINDER'
              and delivery_status in ('PENDING', 'PROCESSING')
              and (payload ->> 'requestId')::bigint = :requestId
            """, nativeQuery = true)
    boolean existsUndeliveredReminder(@Param("requestId") Long requestId);

    /** Crash recovery: events left in PROCESSING by a stopped worker become eligible again. */
    @Modifying
    @Query("""
            update NotificationOutbox o
               set o.deliveryStatus = com.example.employeeplatform.notification.entity.DeliveryStatus.PENDING
             where o.deliveryStatus = com.example.employeeplatform.notification.entity.DeliveryStatus.PROCESSING
            """)
    int resetProcessing();
}
