package com.flagship.support.ticket;

import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketCommentRepository extends JpaRepository<TicketComment, Long> {

    @Query("select c from TicketComment c join fetch c.author where c.ticket.id = :ticketId "
            + "and (:includeInternal = true or c.internal = false) order by c.createdAt asc, c.id asc")
    List<TicketComment> findForTicket(Long ticketId, boolean includeInternal);
}
