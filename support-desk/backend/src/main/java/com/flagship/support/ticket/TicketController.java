package com.flagship.support.ticket;

import com.flagship.support.audit.AuditService;
import com.flagship.support.audit.AuditService.AuditEventDto;
import com.flagship.support.security.AuthUser;
import com.flagship.support.security.CurrentUser;
import com.flagship.support.ticket.TicketDtos.AssignRequest;
import com.flagship.support.ticket.TicketDtos.CommentDto;
import com.flagship.support.ticket.TicketDtos.CommentRequest;
import com.flagship.support.ticket.TicketDtos.CreateTicketRequest;
import com.flagship.support.ticket.TicketDtos.StatusRequest;
import com.flagship.support.ticket.TicketDtos.TicketDto;
import com.flagship.support.ticket.TicketDtos.UpdateTicketRequest;
import com.flagship.support.ticket.TicketService.TicketQuery;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/tickets")
@Tag(name = "Tickets")
public class TicketController {

    private final TicketService service;
    private final AuditService audit;
    private final CurrentUser currentUser;

    public TicketController(TicketService service, AuditService audit, CurrentUser currentUser) {
        this.service = service;
        this.audit = audit;
        this.currentUser = currentUser;
    }

    @Operation(summary = "Search tickets (org-scoped; customers only see their own)",
            description = "Filters: q (title/description text), status, priority, assigneeId (-1 = unassigned). "
                    + "Paging: page, size (max 100), sort=field,dir (id, createdAt, updatedAt, title, status, priority).")
    @GetMapping
    public Page<TicketDto> search(@RequestParam(required = false) @Size(max = 100) String q,
                                  @RequestParam(required = false) TicketStatus status,
                                  @RequestParam(required = false) TicketPriority priority,
                                  @RequestParam(required = false) Long assigneeId,
                                  @PageableDefault(size = 20) Pageable pageable) {
        return service.search(currentUser.get(), new TicketQuery(q, status, priority, assigneeId), pageable);
    }

    @GetMapping("/{id}")
    public TicketDto get(@PathVariable long id) {
        return service.get(currentUser.get(), id);
    }

    @PostMapping
    public ResponseEntity<TicketDto> create(@Valid @RequestBody CreateTicketRequest req) {
        TicketDto t = service.create(currentUser.get(), req);
        return ResponseEntity.created(URI.create("/api/tickets/" + t.id())).body(t);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    public TicketDto update(@PathVariable long id, @Valid @RequestBody UpdateTicketRequest req) {
        return service.update(currentUser.get(), id, req);
    }

    @PutMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    public TicketDto status(@PathVariable long id, @Valid @RequestBody StatusRequest req) {
        return service.changeStatus(currentUser.get(), id, req.status());
    }

    @PutMapping("/{id}/assignee")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    public TicketDto assign(@PathVariable long id, @RequestBody AssignRequest req) {
        return service.assign(currentUser.get(), id, req.assigneeId());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        service.delete(currentUser.get(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/comments")
    public List<CommentDto> comments(@PathVariable long id) {
        return service.comments(currentUser.get(), id);
    }

    @PostMapping("/{id}/comments")
    public ResponseEntity<CommentDto> addComment(@PathVariable long id, @Valid @RequestBody CommentRequest req) {
        return ResponseEntity.status(201).body(service.addComment(currentUser.get(), id, req));
    }

    @GetMapping("/{id}/audit")
    @PreAuthorize("hasAnyRole('ADMIN','AGENT')")
    public List<AuditEventDto> audit(@PathVariable long id) {
        AuthUser me = currentUser.get();
        service.get(me, id); // tenant check (404 if not in caller's org)
        return audit.timeline(me.orgId(), id);
    }
}
