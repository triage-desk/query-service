package dev.eyad_sharkawy.triage_desk.query_service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.eyad_sharkawy.triage_desk.query_service.application.handler.TicketAssignedEventHandler;
import dev.eyad_sharkawy.triage_desk.query_service.application.handler.TicketCreatedEventHandler;
import dev.eyad_sharkawy.triage_desk.query_service.application.handler.TicketResolvedEventHandler;
import dev.eyad_sharkawy.triage_desk.query_service.application.service.TicketQueryService;
import dev.eyad_sharkawy.triage_desk.query_service.infrastructure.config.QueryProperties;
import dev.eyad_sharkawy.triage_desk.query_service.infrastructure.kafka.TicketEventListener;
import dev.eyad_sharkawy.triage_desk.query_service.infrastructure.security.SecurityConfig;
import dev.eyad_sharkawy.triage_desk.query_service.infrastructure.security.TenantResolutionFilter;
import dev.eyad_sharkawy.triage_desk.query_service.infrastructure.web.GlobalExceptionHandler;
import dev.eyad_sharkawy.triage_desk.query_service.infrastructure.web.TicketQueryController;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketDocumentRepository;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketSearchRepository;
import io.micrometer.observation.ObservationPredicate;
import java.time.Clock;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
class QueryServiceApplicationTests {

    @MockitoBean private JwtDecoder jwtDecoder;
    @MockitoBean private TicketDocumentRepository ticketDocumentRepository;
    @MockitoBean private ElasticsearchOperations elasticsearchOperations;
    @MockitoBean private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired private ApplicationContext applicationContext;

    @Test
    @DisplayName("Should load Spring context and wire core query-service beans")
    void contextLoads() {
        assertThat(applicationContext).isNotNull();
        assertThat(applicationContext.getBean(ObjectMapper.class)).isNotNull();
        assertThat(applicationContext.getBean(QueryProperties.class)).isNotNull();
        assertThat(applicationContext.getBean(Clock.class)).isNotNull();
        assertThat(applicationContext.getBean(CommonErrorHandler.class)).isNotNull();
        assertThat(applicationContext.getBean(TicketEventListener.class)).isNotNull();
        assertThat(applicationContext.getBean(TicketCreatedEventHandler.class)).isNotNull();
        assertThat(applicationContext.getBean(TicketAssignedEventHandler.class)).isNotNull();
        assertThat(applicationContext.getBean(TicketResolvedEventHandler.class)).isNotNull();
        assertThat(applicationContext.getBean(TicketSearchRepository.class)).isNotNull();
        assertThat(applicationContext.getBean(TicketQueryService.class)).isNotNull();
        assertThat(applicationContext.getBean(TicketQueryController.class)).isNotNull();
        assertThat(applicationContext.getBean(TenantResolutionFilter.class)).isNotNull();
        assertThat(applicationContext.getBean(SecurityConfig.class)).isNotNull();
        assertThat(applicationContext.getBean(GlobalExceptionHandler.class)).isNotNull();
        assertThat(
                        applicationContext.getBean(
                                "noActuatorObservationPredicate", ObservationPredicate.class))
                .isNotNull();
    }
}
