package com.flagship.support.ticket;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    /** The ONLY way the service loads a single ticket: always scoped by the caller's org. */
    @EntityGraph(attributePaths = {"requester", "assignee"})
    Optional<Ticket> findByIdAndOrgId(Long id, Long orgId);
}
