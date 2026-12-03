package io.github.diogopires2003.api.hexterra;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.diogopires2003.api.PostgresTestConfig;
import java.net.URI;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class HexterraRelayIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    ObjectMapper json;

    @Autowired
    SnapshotStore store;

    private final class Client extends TextWebSocketHandler {
        final BlockingQueue<JsonNode> inbox = new LinkedBlockingQueue<>();
        WebSocketSession session;

        @Override
        protected void handleTextMessage(WebSocketSession s, TextMessage message) throws Exception {
            inbox.add(json.readTree(message.getPayload()));
        }

        void send(String text) throws Exception {
            session.sendMessage(new TextMessage(text));
        }

        JsonNode next() throws InterruptedException {
            return inbox.poll(5, TimeUnit.SECONDS);
        }
    }

    private Client connect() throws Exception {
        Client client = new Client();
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        StandardWebSocketClient ws = new StandardWebSocketClient();
        headers.setOrigin("http://localhost:4321");
        ws.getUserProperties().put("org.apache.tomcat.websocket.BLOCKING_SEND_TIMEOUT", 5000L);
        client.session = ws.execute(client, headers, URI.create("ws://localhost:" + port + "/ws/hexterra")).get(5, TimeUnit.SECONDS);
        client.session.setTextMessageSizeLimit(1024 * 1024);
        return client;
    }

    @Test
    void twoClientsExchangeMessagesThroughARoom() throws Exception {
        Client host = connect();
        Client guest = connect();
        String room;
        String guestId;
        JsonNode got;
        host.send("{\"t\":\"create\"}");
        room = host.next().path("room").asText();

        guest.send("{\"t\":\"join\",\"room\":\"" + room + "\"}");
        guestId = guest.next().path("you").asText();
        assertThat(host.next().path("id").asText()).isEqualTo(guestId);

        guest.send("{\"t\":\"toHost\",\"data\":{\"t\":\"hello\",\"name\":\"Ana\"}}");
        got = host.next();
        assertThat(got.path("t").asText()).isEqualTo("fromGuest");
        assertThat(got.path("data").path("name").asText()).isEqualTo("Ana");

        host.send("{\"t\":\"toGuest\",\"to\":\"" + guestId + "\",\"data\":{\"t\":\"lobby\",\"you\":1}}");
        got = guest.next();
        assertThat(got.path("t").asText()).isEqualTo("fromHost");
        assertThat(got.path("data").path("you").asInt()).isEqualTo(1);
    }

    @Test
    void largeSnapshotsArePersisted() throws Exception {
        Client host = connect();
        String room;
        String big = "x".repeat(200 * 1024);
        host.send("{\"t\":\"create\"}");
        room = host.next().path("room").asText();
        host.send("{\"t\":\"snapshot\",\"data\":{\"state\":{\"blob\":\"" + big + "\"},\"seats\":[]}}");
        host.send("{\"t\":\"ping\"}");
        assertThat(host.next().path("t").asText()).isEqualTo("pong");
        for (int i = 0; i < 50 && store.find(room).isEmpty(); i++) {
            Thread.sleep(100);
        }
        assertThat(store.find(room)).isPresent();
        assertThat(json.readTree(store.find(room).get().snapshot()).path("state").path("blob").asText()).hasSize(big.length());
    }

    @Test
    void foreignOriginsAreRefused() {
        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.setOrigin("https://evil.example");
        var attempt = new StandardWebSocketClient().execute(new TextWebSocketHandler(), headers,
                URI.create("ws://localhost:" + port + "/ws/hexterra"));
        assertThat(attempt).failsWithin(5, TimeUnit.SECONDS);
    }
}
