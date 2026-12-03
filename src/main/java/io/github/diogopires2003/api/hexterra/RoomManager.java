package io.github.diogopires2003.api.hexterra;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.util.RawValue;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RoomManager {

    static final String ROOM_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    static final int MAX_GUESTS = 3;
    static final Duration HOST_GRACE = Duration.ofMinutes(3);
    static final Duration ROOM_IDLE = Duration.ofHours(2);
    static final Duration PEER_SILENCE = Duration.ofSeconds(75);

    private final Map<String, Room> rooms = new ConcurrentHashMap<>();
    private final Map<String, Member> members = new HashMap<>();
    private final SnapshotStore store;
    private final Clock clock;
    private final ObjectMapper json;
    private final SecureRandom random = new SecureRandom();

    private static final class Member {
        final Room room;
        final String clientId;
        final Peer peer;
        Instant lastSeen;

        Member(Room room, String clientId, Peer peer, Instant now) {
            this.room = room;
            this.clientId = clientId;
            this.peer = peer;
            this.lastSeen = now;
        }

        boolean isHost() {
            return clientId == null;
        }
    }

    public RoomManager(SnapshotStore store, Clock clock, ObjectMapper json) {
        this.store = store;
        this.clock = clock;
        this.json = json;
    }

    public synchronized void onMessage(Peer peer, String text) {
        JsonNode msg;
        Member member = members.get(peer.id());
        Instant now = clock.instant();
        try {
            msg = json.readTree(text);
        } catch (JsonProcessingException e) {
            error(peer, "BAD_MESSAGE");
            return;
        }
        if (member != null) {
            member.lastSeen = now;
        }
        switch (msg.path("t").asText()) {
            case "ping" -> send(peer, message("pong"));
            case "create" -> create(peer, member, now);
            case "resume" -> resume(peer, member, msg, now);
            case "join" -> join(peer, member, msg, now);
            case "toHost" -> toHost(peer, member, msg, now);
            case "toGuest" -> toGuest(peer, member, msg, now);
            case "snapshot" -> snapshot(peer, member, msg, now);
            default -> error(peer, "BAD_MESSAGE");
        }
    }

    public synchronized void onClose(Peer peer) {
        Member member = members.remove(peer.id());
        Room room;
        if (member == null) {
            return;
        }
        room = member.room;
        if (member.isHost()) {
            if (room.host != peer) {
                return;
            }
            room.host = null;
            room.hostAwaySince = clock.instant();
            broadcastToGuests(room, message("hostAway"));
        } else {
            room.guests.remove(member.clientId);
            if (room.host != null) {
                send(room.host, message("guestLeft").put("id", member.clientId));
            }
        }
    }

    @Scheduled(fixedDelay = 10_000)
    public synchronized void sweep() {
        Instant now = clock.instant();
        List<Member> silent = new ArrayList<>();
        List<Room> expired = new ArrayList<>();
        for (Member m : members.values()) {
            if (!m.lastSeen.plus(PEER_SILENCE).isAfter(now)) {
                silent.add(m);
            }
        }
        for (Member m : silent) {
            onClose(m.peer);
            m.peer.close();
        }
        for (Room room : rooms.values()) {
            boolean hostGone = room.hostAwaySince != null && !room.hostAwaySince.plus(HOST_GRACE).isAfter(now);
            boolean idle = !room.lastActivity.plus(ROOM_IDLE).isAfter(now);
            if (hostGone || idle) {
                expired.add(room);
            }
        }
        for (Room room : expired) {
            closeRoom(room);
        }
    }

    synchronized int roomCount() {
        return rooms.size();
    }

    private void create(Peer peer, Member member, Instant now) {
        String code;
        String token;
        Room room;
        if (member != null) {
            error(peer, "BAD_MESSAGE");
            return;
        }
        do {
            code = newRoomCode();
        } while (rooms.containsKey(code) || store.find(code).isPresent());
        token = newToken();
        room = new Room(code, hash(token), null, now);
        room.host = peer;
        rooms.put(code, room);
        members.put(peer.id(), new Member(room, null, peer, now));
        send(peer, message("created").put("room", code).put("hostToken", token));
    }

    private void resume(Peer peer, Member member, JsonNode msg, Instant now) {
        String code = msg.path("room").asText();
        String token = msg.path("hostToken").asText();
        Room room;
        Peer previous;
        boolean wasAway;
        ObjectNode reply;
        ArrayNode guests;
        if (member != null) {
            error(peer, "BAD_MESSAGE");
            return;
        }
        room = findOrRestore(code, now).orElse(null);
        if (room == null) {
            error(peer, "NO_ROOM");
            return;
        }
        if (!MessageDigest.isEqual(room.tokenHash.getBytes(StandardCharsets.US_ASCII),
                hash(token).getBytes(StandardCharsets.US_ASCII))) {
            error(peer, "BAD_TOKEN");
            return;
        }
        previous = room.host;
        if (previous != null) {
            members.remove(previous.id());
            previous.close();
        }
        wasAway = room.hostAwaySince != null;
        room.host = peer;
        room.hostAwaySince = null;
        room.lastActivity = now;
        rooms.put(code, room);
        members.put(peer.id(), new Member(room, null, peer, now));
        reply = message("resumed").put("room", code);
        guests = reply.putArray("guests");
        room.guests.keySet().forEach(guests::add);
        if (room.snapshot == null) {
            reply.putNull("snapshot");
        } else {
            reply.putRawValue("snapshot", new RawValue(room.snapshot));
        }
        send(peer, reply);
        if (wasAway) {
            broadcastToGuests(room, message("hostBack"));
        }
    }

    private void join(Peer peer, Member member, JsonNode msg, Instant now) {
        String code = msg.path("room").asText();
        Room room;
        String clientId;
        if (member != null) {
            error(peer, "BAD_MESSAGE");
            return;
        }
        room = findOrRestore(code, now).orElse(null);
        if (room == null) {
            error(peer, "NO_ROOM");
            return;
        }
        if (room.guests.size() >= MAX_GUESTS) {
            error(peer, "FULL");
            return;
        }
        rooms.putIfAbsent(code, room);
        clientId = newClientId();
        room.guests.put(clientId, peer);
        room.lastActivity = now;
        members.put(peer.id(), new Member(room, clientId, peer, now));
        send(peer, message("joined").put("room", code).put("you", clientId));
        if (room.host != null) {
            send(room.host, message("guestJoined").put("id", clientId));
        } else {
            send(peer, message("hostAway"));
        }
    }

    private void toHost(Peer peer, Member member, JsonNode msg, Instant now) {
        Room room;
        ObjectNode out;
        if (member == null || member.isHost() || !msg.has("data")) {
            error(peer, "BAD_MESSAGE");
            return;
        }
        room = member.room;
        room.lastActivity = now;
        if (room.host == null) {
            return;
        }
        out = message("fromGuest").put("from", member.clientId);
        out.set("data", msg.get("data"));
        send(room.host, out);
    }

    private void toGuest(Peer peer, Member member, JsonNode msg, Instant now) {
        Room room;
        Peer target;
        ObjectNode out;
        if (member == null || !member.isHost() || !msg.has("data")) {
            error(peer, "BAD_MESSAGE");
            return;
        }
        room = member.room;
        room.lastActivity = now;
        target = room.guests.get(msg.path("to").asText());
        if (target == null) {
            return;
        }
        out = message("fromHost");
        out.set("data", msg.get("data"));
        send(target, out);
    }

    private void snapshot(Peer peer, Member member, JsonNode msg, Instant now) {
        Room room;
        if (member == null || !member.isHost() || !msg.has("data")) {
            error(peer, "BAD_MESSAGE");
            return;
        }
        room = member.room;
        room.lastActivity = now;
        room.snapshot = msg.get("data").toString();
        store.save(room.code, room.tokenHash, room.snapshot);
    }

    private Optional<Room> findOrRestore(String code, Instant now) {
        Room room = rooms.get(code);
        Optional<StoredRoom> stored;
        if (room != null) {
            return Optional.of(room);
        }
        stored = store.find(code);
        return stored.map(s -> {
            Room restored = new Room(s.room(), s.tokenHash(), s.snapshot(), now);
            restored.hostAwaySince = now;
            return restored;
        });
    }

    private void closeRoom(Room room) {
        List<Peer> peers = new ArrayList<>(room.guests.values());
        rooms.remove(room.code);
        if (room.host != null) {
            peers.add(room.host);
        }
        for (Peer p : peers) {
            members.remove(p.id());
            error(p, "NO_ROOM");
            p.close();
        }
    }

    private void broadcastToGuests(Room room, ObjectNode msg) {
        for (Peer guest : room.guests.values()) {
            send(guest, msg);
        }
    }

    private ObjectNode message(String type) {
        return json.createObjectNode().put("t", type);
    }

    private void error(Peer peer, String code) {
        send(peer, message("error").put("code", code));
    }

    private void send(Peer peer, ObjectNode msg) {
        try {
            peer.send(json.writeValueAsString(msg));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private String newRoomCode() {
        StringBuilder code = new StringBuilder(5);
        for (int i = 0; i < 5; i++) {
            code.append(ROOM_ALPHABET.charAt(random.nextInt(ROOM_ALPHABET.length())));
        }
        return code.toString();
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String newClientId() {
        byte[] bytes = new byte[9];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
