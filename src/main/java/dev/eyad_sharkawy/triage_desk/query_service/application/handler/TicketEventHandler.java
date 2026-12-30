package dev.eyad_sharkawy.triage_desk.query_service.application.handler;

import java.util.UUID;
import org.jspecify.annotations.NullMarked;

@NullMarked
public interface TicketEventHandler<T> {
    String eventType();

    Class<T> payloadType();

    UUID tenantId(T event);

    void handle(T event);
}
