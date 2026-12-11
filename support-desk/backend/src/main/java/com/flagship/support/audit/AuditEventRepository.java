package com.flagship.support.audit;

import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Deliberately exposes no update/delete methods. */
public interface AuditEventRepository extends Repository<AuditEvent, Long> {

    AuditEvent save(AuditEvent event);

    @Query("select e from AuditEvent e join fetch e.actor where e.orgId = :orgId and e.ticketId = :ticketId "
            + "order by e.createdAt asc, e.id asc")
    List<AuditEvent> findTimeline(Long orgId, Long ticketId);
}
