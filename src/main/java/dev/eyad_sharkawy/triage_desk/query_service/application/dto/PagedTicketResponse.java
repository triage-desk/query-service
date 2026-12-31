package dev.eyad_sharkawy.triage_desk.query_service.application.dto;

import java.util.List;
import org.jspecify.annotations.NullMarked;

@NullMarked
public record PagedTicketResponse(
        List<TicketViewResponse> items, int page, int size, long totalElements, int totalPages) {
    public PagedTicketResponse {
        items = items != null ? List.copyOf(items) : List.of();
    }
}
