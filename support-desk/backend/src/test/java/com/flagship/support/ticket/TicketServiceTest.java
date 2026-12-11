package com.flagship.support.ticket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.flagship.support.audit.AuditService;
import com.flagship.support.error.ApiException;
import com.flagship.support.security.AuthUser;
import com.flagship.support.user.UserRepository;
import com.flagship.support.user.Role;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class TicketServiceTest {

    TicketRepository tickets = mock(TicketRepository.class);
    TicketService service = new TicketService(tickets, mock(TicketCommentRepository.class),
            mock(UserRepository.class), mock(AuditService.class));

    @Test
    void sortWhitelistRejectsUnknownProperties() {
        assertThatThrownBy(() -> TicketService.validated(PageRequest.of(0, 10, Sort.by("requester.passwordHash"))))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "INVALID_SORT");
    }

    @Test
    void defaultSortIsNewestFirstWithStableTiebreaker() {
        Pageable p = TicketService.validated(PageRequest.of(2, 25));
        assertThat(p.getPageNumber()).isEqualTo(2);
        assertThat(p.getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(p.getSort().getOrderFor("id")).isNotNull();
    }

    @Test
    void loadIsAlwaysScopedToCallersOrg() {
        AuthUser acmeAgent = new AuthUser(2L, 1L, Role.AGENT, "Alex");
        when(tickets.findByIdAndOrgId(99L, 1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.get(acmeAgent, 99L))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("code", "NOT_FOUND");
    }
}
