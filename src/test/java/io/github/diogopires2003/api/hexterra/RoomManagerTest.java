package io.github.diogopires2003.api.hexterra;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RoomManagerTest {

    private final ObjectMapper json = new ObjectMapper();
    private MutableClock clock;
    private MemorySnapshotStore store;
    private RoomManager manager;
    private FakePeer host;

    @BeforeEach
    void setUp() {
        clock = new MutableClock();
        store = new MemorySnapshotStore();
        manager = new RoomManager(store, clock, json);
        host = new FakePeer("host");
    }

    private String create() {
        manager.onMessage(host, "{\"t\":\"create\"}");
        return host.last().path("room").asText();
    }

    private FakePeer join(String room, String id) {
        FakePeer guest = new FakePeer(id);
        manager.onMessage(guest, "{\"t\":\"join\",\"room\":\"" + room + "\"}");
        return guest;
    }

    @Test
    void createAssignsCodeAndToken() {
        JsonNode created;
        manager.onMessage(host, "{\"t\":\"create\"}");
        created = host.last();
        assertThat(created.path("t").asText()).isEqualTo("created");
        assertThat(created.path("room").asText()).matches("[" + RoomManager.ROOM_ALPHABET + "]{5}");
        assertThat(created.path("hostToken").asText()).hasSizeGreaterThan(20);
    }

    @Test
    void joinNotifiesBothSides() {
        String room = create();
        FakePeer guest = join(room, "g1");
        String you = guest.last().path("you").asText();
        assertThat(guest.last().path("t").asText()).isEqualTo("joined");
        assertThat(guest.last().path("room").asText()).isEqualTo(room);
        assertThat(host.last().path("t").asText()).isEqualTo("guestJoined");
        assertThat(host.last().path("id").asText()).isEqualTo(you);
    }

    @Test
    void joinUnknownRoomFails() {
        FakePeer guest = join("ZZZZZ", "g1");
        assertThat(guest.last().path("code").asText()).isEqualTo("NO_ROOM");
    }

    @Test
    void roomHoldsAtMostThreeGuests() {
        String room = create();
        join(room, "g1");
        join(room, "g2");
        join(room, "g3");
        FakePeer fourth = join(room, "g4");
        assertThat(fourth.last().path("t").asText()).isEqualTo("error");
        assertThat(fourth.last().path("code").asText()).isEqualTo("FULL");
    }

    @Test
    void routesMessagesBetweenHostAndGuests() {
        String room = create();
        FakePeer a = join(room, "a");
        FakePeer b = join(room, "b");
        String aId = a.last().path("you").asText();
        manager.onMessage(a, "{\"t\":\"toHost\",\"data\":{\"t\":\"hello\",\"name\":\"Ana\"}}");
        assertThat(host.last().path("t").asText()).isEqualTo("fromGuest");
        assertThat(host.last().path("from").asText()).isEqualTo(aId);
        assertThat(host.last().path("data").path("name").asText()).isEqualTo("Ana");

        manager.onMessage(host, "{\"t\":\"toGuest\",\"to\":\"" + aId + "\",\"data\":{\"t\":\"full\"}}");
        assertThat(a.last().path("t").asText()).isEqualTo("fromHost");
        assertThat(a.last().path("data").path("t").asText()).isEqualTo("full");
        assertThat(b.types()).containsExactly("joined");
    }

    @Test
    void guestLeavingIsReported() {
        String room = create();
        FakePeer a = join(room, "a");
        String aId = a.last().path("you").asText();
        manager.onClose(a);
        assertThat(host.last().path("t").asText()).isEqualTo("guestLeft");
        assertThat(host.last().path("id").asText()).isEqualTo(aId);
    }

    @Test
    void hostCanResumeWithinGrace() {
        String room = create();
        String token = host.last().path("hostToken").asText();
        FakePeer guest = join(room, "g1");
        String guestId = guest.last().path("you").asText();
        FakePeer back = new FakePeer("host2");
        JsonNode resumed;
        manager.onMessage(host, "{\"t\":\"snapshot\",\"data\":{\"state\":{\"turn\":3},\"seats\":[]}}");
        manager.onClose(host);
        assertThat(guest.last().path("t").asText()).isEqualTo("hostAway");

        clock.advance(Duration.ofMinutes(1));
        manager.onMessage(guest, "{\"t\":\"ping\"}");
        clock.advance(Duration.ofMinutes(1));
        manager.onMessage(guest, "{\"t\":\"ping\"}");
        manager.sweep();
        manager.onMessage(back, "{\"t\":\"resume\",\"room\":\"" + room + "\",\"hostToken\":\"" + token + "\"}");
        resumed = back.last();
        assertThat(resumed.path("t").asText()).isEqualTo("resumed");
        assertThat(resumed.path("guests").get(0).asText()).isEqualTo(guestId);
        assertThat(resumed.path("snapshot").path("state").path("turn").asInt()).isEqualTo(3);
        assertThat(guest.last().path("t").asText()).isEqualTo("hostBack");
    }

    @Test
    void roomClosesWhenHostMissesGrace() {
        String room = create();
        FakePeer guest = join(room, "g1");
        manager.onClose(host);
        clock.advance(RoomManager.HOST_GRACE);
        manager.onMessage(guest, "{\"t\":\"ping\"}");
        manager.sweep();
        assertThat(guest.last().path("t").asText()).isEqualTo("error");
        assertThat(guest.closed).isTrue();
        assertThat(manager.roomCount()).isZero();
    }

    @Test
    void resumeWithWrongTokenIsRejected() {
        String room = create();
        FakePeer intruder = new FakePeer("x");
        manager.onMessage(intruder, "{\"t\":\"resume\",\"room\":\"" + room + "\",\"hostToken\":\"nope\"}");
        assertThat(intruder.last().path("code").asText()).isEqualTo("BAD_TOKEN");
    }

    @Test
    void resumeRestoresRoomFromStoreAfterRestart() {
        String room = create();
        String token = host.last().path("hostToken").asText();
        RoomManager restarted = new RoomManager(store, clock, json);
        FakePeer back = new FakePeer("host2");
        manager.onMessage(host, "{\"t\":\"snapshot\",\"data\":{\"state\":null,\"seats\":[{\"name\":\"Diogo\"}]}}");
        restarted.onMessage(back, "{\"t\":\"resume\",\"room\":\"" + room + "\",\"hostToken\":\"" + token + "\"}");
        assertThat(back.last().path("t").asText()).isEqualTo("resumed");
        assertThat(back.last().path("snapshot").path("seats").get(0).path("name").asText()).isEqualTo("Diogo");
        assertThat(store.rows.get(room).tokenHash()).isNotEqualTo(token);
    }

    @Test
    void guestCanJoinRestoredRoomBeforeHostReturns() {
        String room = create();
        RoomManager restarted = new RoomManager(store, clock, json);
        FakePeer guest = new FakePeer("g1");
        manager.onMessage(host, "{\"t\":\"snapshot\",\"data\":{\"state\":null,\"seats\":[]}}");
        restarted.onMessage(guest, "{\"t\":\"join\",\"room\":\"" + room + "\"}");
        assertThat(guest.types()).containsExactly("joined", "hostAway");
    }

    @Test
    void idleRoomsExpire() {
        create();
        clock.advance(RoomManager.ROOM_IDLE.minusMinutes(1));
        manager.onMessage(host, "{\"t\":\"ping\"}");
        manager.sweep();
        assertThat(manager.roomCount()).isEqualTo(1);
        clock.advance(Duration.ofMinutes(1));
        manager.onMessage(host, "{\"t\":\"ping\"}");
        manager.sweep();
        assertThat(manager.roomCount()).isZero();
        assertThat(host.closed).isTrue();
    }

    @Test
    void silentPeersAreDropped() {
        String room = create();
        FakePeer guest = join(room, "g1");
        clock.advance(RoomManager.PEER_SILENCE.minusSeconds(10));
        manager.onMessage(host, "{\"t\":\"ping\"}");
        clock.advance(Duration.ofSeconds(10));
        manager.sweep();
        assertThat(guest.closed).isTrue();
        assertThat(host.closed).isFalse();
        assertThat(host.last().path("t").asText()).isEqualTo("guestLeft");
    }

    @Test
    void pingAnswersPong() {
        FakePeer peer = new FakePeer("p");
        manager.onMessage(peer, "{\"t\":\"ping\"}");
        assertThat(peer.last().path("t").asText()).isEqualTo("pong");
    }

    @Test
    void malformedMessagesAreRejected() {
        FakePeer peer = new FakePeer("p");
        manager.onMessage(peer, "not json");
        assertThat(peer.last().path("code").asText()).isEqualTo("BAD_MESSAGE");
        manager.onMessage(peer, "{\"t\":\"toHost\",\"data\":1}");
        assertThat(peer.last().path("code").asText()).isEqualTo("BAD_MESSAGE");
    }
}
