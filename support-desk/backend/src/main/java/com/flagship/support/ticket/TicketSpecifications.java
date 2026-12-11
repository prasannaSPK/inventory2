package com.flagship.support.ticket;

import jakarta.persistence.criteria.JoinType;
import java.util.Locale;
import org.springframework.data.jpa.domain.Specification;

/** Composable filters. {@link #inOrg} is always applied by the service - it is not optional. */
public final class TicketSpecifications {

    private TicketSpecifications() {
    }

    public static Specification<Ticket> inOrg(long orgId) {
        return (root, q, cb) -> cb.equal(root.get("orgId"), orgId);
    }

    public static Specification<Ticket> requestedBy(long userId) {
        return (root, q, cb) -> cb.equal(root.get("requester").get("id"), userId);
    }

    public static Specification<Ticket> hasStatus(TicketStatus status) {
        return status == null ? null : (root, q, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Ticket> hasPriority(TicketPriority priority) {
        return priority == null ? null : (root, q, cb) -> cb.equal(root.get("priority"), priority);
    }

    /** assigneeId = -1 means "unassigned". */
    public static Specification<Ticket> assignedTo(Long assigneeId) {
        if (assigneeId == null) {
            return null;
        }
        if (assigneeId == -1L) {
            return (root, q, cb) -> cb.isNull(root.get("assignee"));
        }
        return (root, q, cb) -> cb.equal(root.join("assignee", JoinType.LEFT).get("id"), assigneeId);
    }

    public static Specification<Ticket> matchesText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String pattern = "%" + text.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return (root, q, cb) -> cb.or(
                cb.like(cb.lower(root.get("title")), pattern, '\\'),
                cb.like(cb.lower(root.get("description")), pattern, '\\'));
    }
}
