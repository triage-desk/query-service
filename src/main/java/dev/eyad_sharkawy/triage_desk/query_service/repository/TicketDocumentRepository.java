package dev.eyad_sharkawy.triage_desk.query_service.repository;

import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import java.util.UUID;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

@NullMarked
public interface TicketDocumentRepository extends ElasticsearchRepository<TicketDocument, UUID> {}
