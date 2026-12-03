package io.github.diogopires2003.api.hexterra;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

final class Room {

    final String code;
    final String tokenHash;
    final Map<String, Peer> guests = new LinkedHashMap<>();
    Peer host;
    Instant hostAwaySince;
    Instant lastActivity;
    String snapshot;

    Room(String code, String tokenHash, String snapshot, Instant now) {
        this.code = code;
        this.tokenHash = tokenHash;
        this.snapshot = snapshot;
        this.lastActivity = now;
    }
}
