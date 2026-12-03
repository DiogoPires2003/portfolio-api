package io.github.diogopires2003.api.hexterra;

public interface Peer {

    String id();

    void send(String text);

    void close();
}
