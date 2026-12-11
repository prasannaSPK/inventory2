package com.flagship.support.ticket;

import com.flagship.support.user.UserDtos.UserRef;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;

public final class TicketDtos {
    private TicketDtos() {
    }

    public record TicketDto(Long id, String title, String description, TicketStatus status, TicketPriority priority,
                            UserRef requester, UserRef assignee, long version, Instant createdAt, Instant updatedAt) {
        public static TicketDto from(Ticket t) {
            return new TicketDto(t.getId(), t.getTitle(), t.getDescription(), t.getStatus(), t.getPriority(),
                    UserRef.from(t.getRequester()), UserRef.from(t.getAssignee()), t.getVersion(),
                    t.getCreatedAt(), t.getUpdatedAt());
        }
    }

    /** No orgId / requesterId fields: both are derived from the JWT. */
    public record CreateTicketRequest(
            @NotBlank @Size(max = 200) String title,
            @NotBlank @Size(max = 10_000) String description,
            TicketPriority priority) {
    }

    /** Partial update; {@code version} enables optimistic locking when supplied. */
    public record UpdateTicketRequest(
            @Size(min = 1, max = 200) String title,
            @Size(min = 1, max = 10_000) String description,
            TicketPriority priority,
            Long version) {
    }

    public record StatusRequest(@NotNull TicketStatus status) {
    }

    /** {@code assigneeId = null} unassigns. */
    public record AssignRequest(Long assigneeId) {
    }

    public record CommentRequest(@NotBlank @Size(max = 5_000) String body, boolean internal) {
    }

    public record CommentDto(Long id, UserRef author, String body, boolean internal, Instant createdAt) {
        public static CommentDto from(TicketComment c) {
            return new CommentDto(c.getId(), UserRef.from(c.getAuthor()), c.getBody(), c.isInternal(), c.getCreatedAt());
        }
    }
}
