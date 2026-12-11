package com.flagship.support.ticket;

import static com.flagship.support.ticket.TicketSpecifications.assignedTo;
import static com.flagship.support.ticket.TicketSpecifications.hasPriority;
import static com.flagship.support.ticket.TicketSpecifications.hasStatus;
import static com.flagship.support.ticket.TicketSpecifications.inOrg;
import static com.flagship.support.ticket.TicketSpecifications.matchesText;
import static com.flagship.support.ticket.TicketSpecifications.requestedBy;

import com.flagship.support.audit.AuditService;
import com.flagship.support.error.ApiException;
import com.flagship.support.security.AuthUser;
import com.flagship.support.ticket.TicketDtos.CommentDto;
import com.flagship.support.ticket.TicketDtos.CommentRequest;
import com.flagship.support.ticket.TicketDtos.CreateTicketRequest;
import com.flagship.support.ticket.TicketDtos.TicketDto;
import com.flagship.support.ticket.TicketDtos.UpdateTicketRequest;
import com.flagship.support.user.User;
import com.flagship.support.user.UserRepository;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * All tenant scoping lives here: every read/write goes through {@link #load(AuthUser, long)} or
 * {@link TicketSpecifications#inOrg}. A ticket in another org is indistinguishable from a missing
 * one (404), so IDs cannot be probed across tenants. Role checks are enforced with
 * {@code @PreAuthorize} on the controller; row-level rules (customer sees own tickets) live here.
 */
@Service
public class TicketService {

    static final Set<String> SORTABLE = Set.of("id", "createdAt", "updatedAt", "title", "status", "priority");

    public record TicketQuery(String q, TicketStatus status, TicketPriority priority, Long assigneeId) {
    }

    private final TicketRepository tickets;
    private final TicketCommentRepository comments;
    private final UserRepository users;
    private final AuditService audit;

    public TicketService(TicketRepository tickets, TicketCommentRepository comments, UserRepository users,
                         AuditService audit) {
        this.tickets = tickets;
        this.comments = comments;
        this.users = users;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<TicketDto> search(AuthUser me, TicketQuery query, Pageable pageable) {
        Specification<Ticket> spec = Specification.where(inOrg(me.orgId()))
                .and(hasStatus(query.status()))
                .and(hasPriority(query.priority()))
                .and(assignedTo(query.assigneeId()))
                .and(matchesText(query.q()));
        if (me.isCustomer()) {
            spec = spec.and(requestedBy(me.userId()));
        }
        return tickets.findAll(spec, validated(pageable)).map(TicketDto::from);
    }

    @Transactional(readOnly = true)
    public TicketDto get(AuthUser me, long id) {
        return TicketDto.from(load(me, id));
    }

    @Transactional
    public TicketDto create(AuthUser me, CreateTicketRequest req) {
        User requester = actor(me);
        Ticket t = tickets.save(new Ticket(me.orgId(), req.title().trim(), req.description(), req.priority(), requester));
        audit.record(me.orgId(), t.getId(), requester, "TICKET_CREATED", null, null, t.getTitle());
        return TicketDto.from(t);
    }

    @Transactional
    public TicketDto update(AuthUser me, long id, UpdateTicketRequest req) {
        Ticket t = load(me, id);
        checkVersion(t, req.version());
        User actor = actor(me);
        if (req.title() != null) {
            audit.recordChange(me.orgId(), id, actor, "TITLE_CHANGED", "title", t.getTitle(), req.title());
            t.setTitle(req.title());
        }
        if (req.description() != null) {
            audit.recordChange(me.orgId(), id, actor, "DESCRIPTION_CHANGED", "description", "(previous)", "(updated)");
            t.setDescription(req.description());
        }
        if (req.priority() != null) {
            audit.recordChange(me.orgId(), id, actor, "PRIORITY_CHANGED", "priority", t.getPriority(), req.priority());
            t.setPriority(req.priority());
        }
        return TicketDto.from(tickets.saveAndFlush(t));
    }

    @Transactional
    public TicketDto changeStatus(AuthUser me, long id, TicketStatus status) {
        Ticket t = load(me, id);
        audit.recordChange(me.orgId(), id, actor(me), "STATUS_CHANGED", "status", t.getStatus(), status);
        t.setStatus(status);
        return TicketDto.from(tickets.saveAndFlush(t));
    }

    @Transactional
    public TicketDto assign(AuthUser me, long id, Long assigneeId) {
        Ticket t = load(me, id);
        User assignee = null;
        if (assigneeId != null) {
            // Tenant-scoped lookup: an agent from another org is treated as "not found".
            assignee = users.findByIdAndOrganizationId(assigneeId, me.orgId())
                    .filter(User::isStaff)
                    .filter(User::isActive)
                    .orElseThrow(() -> ApiException.badRequest("INVALID_ASSIGNEE",
                            "Assignee must be an active agent or admin in your organisation"));
        }
        String oldName = t.getAssignee() == null ? null : t.getAssignee().getFullName();
        String newName = assignee == null ? null : assignee.getFullName();
        if (!Objects.equals(t.getAssignee() == null ? null : t.getAssignee().getId(), assigneeId)) {
            audit.record(me.orgId(), id, actor(me), "ASSIGNEE_CHANGED", "assignee", oldName, newName);
        }
        t.setAssignee(assignee);
        return TicketDto.from(tickets.saveAndFlush(t));
    }

    @Transactional
    public void delete(AuthUser me, long id) {
        Ticket t = load(me, id);
        audit.record(me.orgId(), id, actor(me), "TICKET_DELETED", null, t.getTitle(), null);
        tickets.delete(t);
    }

    @Transactional(readOnly = true)
    public List<CommentDto> comments(AuthUser me, long ticketId) {
        load(me, ticketId);
        return comments.findForTicket(ticketId, me.isStaff()).stream().map(CommentDto::from).toList();
    }

    @Transactional
    public CommentDto addComment(AuthUser me, long ticketId, CommentRequest req) {
        if (req.internal() && !me.isStaff()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Only staff can add internal notes", null);
        }
        Ticket t = load(me, ticketId);
        User author = actor(me);
        TicketComment c = comments.save(new TicketComment(t, author, req.body().trim(), req.internal()));
        audit.record(me.orgId(), ticketId, author, "COMMENT_ADDED", req.internal() ? "internal" : "public", null,
                abbreviate(c.getBody()));
        return CommentDto.from(c);
    }

    /** Org-scoped + (for customers) requester-scoped load. Anything else -> 404. */
    Ticket load(AuthUser me, long id) {
        return tickets.findByIdAndOrgId(id, me.orgId())
                .filter(t -> !me.isCustomer() || t.getRequester().getId().equals(me.userId()))
                .orElseThrow(() -> ApiException.notFound("Ticket", id));
    }

    private User actor(AuthUser me) {
        return users.findByIdAndOrganizationId(me.userId(), me.orgId())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Unknown user", null));
    }

    private static void checkVersion(Ticket t, Long expected) {
        if (expected != null && expected != t.getVersion()) {
            throw ApiException.conflict("CONCURRENT_MODIFICATION",
                    "Ticket was modified by someone else. Reload and try again.",
                    Map.of("currentVersion", t.getVersion()));
        }
    }

    static Pageable validated(Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!SORTABLE.contains(order.getProperty())) {
                throw ApiException.badRequest("INVALID_SORT", "Cannot sort by '" + order.getProperty()
                        + "'. Allowed: " + SORTABLE);
            }
        }
        Sort sort = pageable.getSort().isSorted() ? pageable.getSort() : Sort.by(Sort.Direction.DESC, "createdAt");
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), sort.and(Sort.by("id")));
    }

    private static String abbreviate(String s) {
        return s.length() <= 80 ? s : s.substring(0, 77) + "...";
    }
}
