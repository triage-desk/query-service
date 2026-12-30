package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationPredicate;
import org.junit.jupiter.api.Test;
import org.springframework.http.server.observation.ServerRequestObservationContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ObservabilityConfigTest {

    private final ObservationPredicate predicate =
            new ObservabilityConfig().noActuatorObservationPredicate();

    @Test
    void shouldSuppressActuatorRequests() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        ServerRequestObservationContext context =
                new ServerRequestObservationContext(request, new MockHttpServletResponse());

        assertThat(predicate.test("http.server.requests", context)).isFalse();
    }

    @Test
    void shouldAllowApiRequestsAndNullUriAndNonServerContexts() {
        MockHttpServletRequest apiRequest =
                new MockHttpServletRequest("GET", "/api/v1/acme/tickets");
        ServerRequestObservationContext apiContext =
                new ServerRequestObservationContext(apiRequest, new MockHttpServletResponse());

        MockHttpServletRequest nullUriRequest = new MockHttpServletRequest();
        nullUriRequest.setRequestURI(null);
        ServerRequestObservationContext nullUriContext =
                new ServerRequestObservationContext(nullUriRequest, new MockHttpServletResponse());

        assertThat(predicate.test("http.server.requests", apiContext)).isTrue();
        assertThat(predicate.test("http.server.requests", nullUriContext)).isTrue();
        assertThat(predicate.test("kafka.consumer", new Observation.Context())).isTrue();
    }
}
