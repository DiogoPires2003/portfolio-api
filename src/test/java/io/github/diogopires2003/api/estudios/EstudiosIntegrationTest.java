package io.github.diogopires2003.api.estudios;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.diogopires2003.api.IntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

class EstudiosIntegrationTest extends IntegrationTest {

    @Autowired
    TestRestTemplate http;

    @Autowired
    JdbcTemplate jdbc;

    private HttpHeaders auth;

    @BeforeEach
    void login() {
        String token = (String) http.postForObject("/api/auth/login", Map.of("password", PASSWORD), Map.class).get("token");
        jdbc.update("DELETE FROM estudios.evento");
        jdbc.update("DELETE FROM estudios.asignatura");
        auth = new HttpHeaders();
        auth.setBearerAuth(token);
    }

    private ResponseEntity<JsonNode> call(HttpMethod method, String url, Object body) {
        return http.exchange(url, method, new HttpEntity<>(body, auth), JsonNode.class);
    }

    private JsonNode evento(String titulo, String inicio, String fin, String asignaturaId) {
        Map<String, Object> body = new java.util.HashMap<>();
        body.put("titulo", titulo);
        body.put("tipo", "EXAMEN");
        body.put("asignaturaId", asignaturaId);
        body.put("inicio", inicio);
        body.put("fin", fin);
        body.put("todoElDia", false);
        body.put("notas", "Tema 1-4");
        return call(HttpMethod.POST, "/api/estudios/eventos", body).getBody();
    }

    @Test
    void asignaturasCrud() {
        ResponseEntity<JsonNode> created = call(HttpMethod.POST, "/api/estudios/asignaturas",
                Map.of("nombre", "Redes", "color", "#ff5500", "curso", "3º"));
        String id = created.getBody().path("id").asText();
        assertThat(created.getStatusCode().value()).isEqualTo(201);

        call(HttpMethod.PUT, "/api/estudios/asignaturas/" + id, Map.of("nombre", "Redes II", "color", "#00aaff"));
        JsonNode list = call(HttpMethod.GET, "/api/estudios/asignaturas", null).getBody();
        assertThat(list).hasSize(1);
        assertThat(list.get(0).path("nombre").asText()).isEqualTo("Redes II");
        assertThat(list.get(0).path("curso").isNull()).isTrue();

        assertThat(call(HttpMethod.DELETE, "/api/estudios/asignaturas/" + id, null).getStatusCode().value()).isEqualTo(204);
        assertThat(call(HttpMethod.GET, "/api/estudios/asignaturas", null).getBody()).isEmpty();
        assertThat(call(HttpMethod.DELETE, "/api/estudios/asignaturas/" + id, null).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void eventosByRangeAndEstado() {
        String asig = call(HttpMethod.POST, "/api/estudios/asignaturas", Map.of("nombre", "IA", "color", "#123456")).getBody().path("id").asText();
        JsonNode examen = evento("Parcial", "2026-03-10T08:00:00Z", "2026-03-10T10:00:00Z", asig);
        evento("Entrega", "2026-04-01T21:59:00Z", null, null);
        JsonNode marzo;
        JsonNode done;
        assertThat(examen.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(examen.path("origen").asText()).isEqualTo("MANUAL");
        assertThat(examen.path("asignaturaId").asText()).isEqualTo(asig);

        marzo = call(HttpMethod.GET, "/api/estudios/eventos?desde=2026-03-01T00:00:00Z&hasta=2026-04-01T00:00:00Z", null).getBody();
        assertThat(marzo).hasSize(1);
        assertThat(marzo.get(0).path("titulo").asText()).isEqualTo("Parcial");
        assertThat(marzo.get(0).path("inicio").asText()).isEqualTo("2026-03-10T08:00:00Z");

        done = call(HttpMethod.PATCH, "/api/estudios/eventos/" + examen.path("id").asText() + "/estado", Map.of("estado", "HECHO")).getBody();
        assertThat(done.path("estado").asText()).isEqualTo("HECHO");
        assertThat(done.path("notas").asText()).isEqualTo("Tema 1-4");
    }

    @Test
    void eventosSpanningTheRangeStartAreIncluded() {
        evento("Prácticas", "2026-02-25T00:00:00Z", "2026-03-02T00:00:00Z", null);
        JsonNode marzo = call(HttpMethod.GET, "/api/estudios/eventos?desde=2026-03-01T00:00:00Z&hasta=2026-04-01T00:00:00Z", null).getBody();
        assertThat(marzo).hasSize(1);
    }

    @Test
    void updatingAndDeletingEventos() {
        JsonNode e = evento("Parcial", "2026-03-10T08:00:00Z", null, null);
        String url = "/api/estudios/eventos/" + e.path("id").asText();
        Map<String, Object> changed = Map.of("titulo", "Final", "tipo", "ENTREGA", "inicio", "2026-06-01T00:00:00Z", "todoElDia", true);
        JsonNode updated = call(HttpMethod.PUT, url, changed).getBody();
        assertThat(updated.path("titulo").asText()).isEqualTo("Final");
        assertThat(updated.path("todoElDia").asBoolean()).isTrue();
        assertThat(call(HttpMethod.DELETE, url, null).getStatusCode().value()).isEqualTo(204);
        assertThat(call(HttpMethod.PUT, url, changed).getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void deletingAnAsignaturaKeepsItsEventos() {
        String asig = call(HttpMethod.POST, "/api/estudios/asignaturas", Map.of("nombre", "IA", "color", "#123456")).getBody().path("id").asText();
        evento("Parcial", "2026-03-10T08:00:00Z", null, asig);
        call(HttpMethod.DELETE, "/api/estudios/asignaturas/" + asig, null);
        JsonNode marzo = call(HttpMethod.GET, "/api/estudios/eventos?desde=2026-03-01T00:00:00Z&hasta=2026-04-01T00:00:00Z", null).getBody();
        assertThat(marzo.get(0).path("asignaturaId").isNull()).isTrue();
    }

    @Test
    void invalidInputIsABadRequest() {
        assertThat(call(HttpMethod.POST, "/api/estudios/eventos", Map.of("titulo", "X", "tipo", "FIESTA", "inicio", "2026-01-01T00:00:00Z")).getStatusCode().value()).isEqualTo(400);
        assertThat(call(HttpMethod.POST, "/api/estudios/asignaturas", Map.of("color", "#fff")).getStatusCode().value()).isEqualTo(400);
        assertThat(call(HttpMethod.GET, "/api/estudios/eventos", null).getStatusCode().value()).isEqualTo(400);
    }
}
