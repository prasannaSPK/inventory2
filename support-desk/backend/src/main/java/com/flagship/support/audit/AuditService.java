package com.flagship.support.audit;

import com.flagship.support.user.User;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    public record AuditEventDto(Long id, Long ticketId, Long actorId, String actorName, String action, String field,
                                String oldValue, String newValue, Instant createdAt) {
        static AuditEventDto from(AuditEvent e) {
            return new AuditEventDto(e.getId(), e.getTicketId(), e.getActor().getId(), e.getActor().getFullName(),
                    e.getAction(), e.getField(), e.getOldValue(), e.getNewValue(), e.getCreatedAt());
        }
    }

    private final AuditEventRepository repo;

    public AuditService(AuditEventRepository repo) {
        this.repo = repo;
    }

    /** Joins the caller's transaction: the audit row commits or rolls back together with the change. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(long orgId, Long ticketId, User actor, String action, String field, Object oldValue,
                       Object newValue) {
        repo.save(new AuditEvent(orgId, ticketId, actor, action, field, str(oldValue), str(newValue)));
    }

    /** Records only if the value actually changed. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordChange(long orgId, long ticketId, User actor, String action, String field, Object oldValue,
                             Object newValue) {
        if (!Objects.equals(str(oldValue), str(newValue))) {
            record(orgId, ticketId, actor, action, field, oldValue, newValue);
        }
    }

    @Transactional(readOnly = true)
    public List<AuditEventDto> timeline(long orgId, long ticketId) {
        return repo.findTimeline(orgId, ticketId).stream().map(AuditEventDto::from).toList();
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }
}
