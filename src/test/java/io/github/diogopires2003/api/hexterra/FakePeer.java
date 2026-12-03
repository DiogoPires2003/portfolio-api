package io.github.diogopires2003.api.hexterra;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;

class FakePeer implements Peer {

    private static final ObjectMapper JSON = new ObjectMapper();

    private final String id;
    final List<JsonNode> inbox = new ArrayList<>();
    boolean closed;

    FakePeer(String id) {
        this.id = id;
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public void send(String text) {
        try {
            inbox.add(JSON.readTree(text));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void close() {
        closed = true;
    }

    JsonNode last() {
        return inbox.getLast();
    }

    List<String> types() {
        return inbox.stream().map(m -> m.path("t").asText()).toList();
    }
}
