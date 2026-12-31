package dev.eyad_sharkawy.triage_desk.query_service.integration;

import java.time.Duration;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.elasticsearch.ElasticsearchContainer;
import org.testcontainers.kafka.KafkaContainer;

@SpringBootTest
@ActiveProfiles("integration")
@EnabledIf("isDockerAvailable")
public abstract class AbstractQueryIntegrationTest {

    static final ElasticsearchContainer ELASTICSEARCH =
            new ElasticsearchContainer("docker.elastic.co/elasticsearch/elasticsearch:9.4.5")
                    .withEnv("discovery.type", "single-node")
                    .withEnv("xpack.security.enabled", "false")
                    .withEnv("xpack.security.http.ssl.enabled", "false")
                    .withEnv("xpack.security.transport.ssl.enabled", "false")
                    .withEnv("ES_JAVA_OPTS", "-Xms512m -Xmx512m")
                    .withStartupTimeout(Duration.ofMinutes(3));

    static final KafkaContainer KAFKA = new KafkaContainer("apache/kafka-native:3.8.0");

    @MockitoBean protected JwtDecoder jwtDecoder;

    static boolean isDockerAvailable() {
        return DockerClientFactory.instance().isDockerAvailable();
    }

    @DynamicPropertySource
    static void registerContainerProperties(DynamicPropertyRegistry registry) {
        if (!ELASTICSEARCH.isRunning()) {
            ELASTICSEARCH.start();
        }
        if (!KAFKA.isRunning()) {
            KAFKA.start();
        }
        registry.add(
                "spring.elasticsearch.uris", () -> "http://" + ELASTICSEARCH.getHttpHostAddress());
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }
}
