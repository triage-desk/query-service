package dev.eyad_sharkawy.triage_desk.query_service;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.micrometer.observation.ObservationPredicate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
class QueryServiceApplicationTests {

    @MockitoBean private JwtDecoder jwtDecoder;

    @Autowired private ApplicationContext applicationContext;

    @Test
    @DisplayName("Should load Spring context and wire core query-service scaffold beans")
    void contextLoads() {
        assertThat(applicationContext).isNotNull();
        assertThat(applicationContext.getBean(ObjectMapper.class)).isNotNull();
        assertThat(
                        applicationContext.getBean(
                                "noActuatorObservationPredicate", ObservationPredicate.class))
                .isNotNull();
    }
}
