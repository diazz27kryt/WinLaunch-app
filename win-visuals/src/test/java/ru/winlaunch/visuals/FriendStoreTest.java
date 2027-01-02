package ru.winlaunch.visuals;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The friends list on its own: saving, removing, adding twice, UUID checks and a broken file. */
class FriendStoreTest {
    private static final UUID A = UUID.fromString("11111111-2222-3333-4444-555555555555");
    private static final UUID B = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");

    @TempDir
    Path dir;

    private Path file() {
        return dir.resolve("winvisuals-friends.json");
    }

    private FriendStore reopen() {
        FriendStore s = new FriendStore(file());
        s.load();
        return s;
    }

    @Test
    void missingFileGivesEmptyList() {
        FriendStore s = reopen();
        assertEquals(0, s.size());
        assertFalse(s.recovered());
    }

    @Test
    void saveAndLoadKeepsEverything() {
        FriendStore s = reopen();
        assertEquals(FriendStore.AddResult.ADDED, s.add(A, "Alex"));
        s.add(B, "Bob");
        s.setColor(A, "#ff8800");
        s.find(B).hidden = true;
        s.find(B).hudHidden = true;
        s.settings().enabled = true;
        s.settings().size = 1.5f;
        s.settings().alpha = 0.6f;
        s.settings().hudCompact = true;
        assertTrue(s.save());

        FriendStore r = reopen();
        assertEquals(2, r.size());
        assertEquals("Alex", r.find(A).name);
        assertEquals("FF8800", r.find(A).color);
        assertTrue(r.find(B).hidden);
        assertTrue(r.find(B).hudHidden);
        assertFalse(r.find(A).hidden);
        assertTrue(r.settings().enabled);
        assertEquals(1.5f, r.settings().size);
        assertEquals(0.6f, r.settings().alpha);
        assertTrue(r.settings().hudCompact);
        assertEquals(A, r.list().get(0).id());
    }

    @Test
    void removeSurvivesRestart() {
        FriendStore s = reopen();
        s.add(A, "Alex");
        s.add(B, "Bob");
        assertTrue(s.remove(A));
        assertFalse(s.remove(A));
        s.save();
        FriendStore r = reopen();
        assertEquals(1, r.size());
        assertNull(r.find(A));
        assertNotNull(r.find(B));
    }

    @Test
    void addingTheSameUuidTwiceKeepsOneEntryAndRefreshesTheName() {
        FriendStore s = reopen();
        assertEquals(FriendStore.AddResult.ADDED, s.add(A, "Alex"));
        s.setColor(A, "123456");
        assertEquals(FriendStore.AddResult.UPDATED, s.add(A, "AlexNew"));
        assertEquals(1, s.size());
        assertEquals("AlexNew", s.find(A).name);
        assertEquals("123456", s.find(A).color); // the chosen colour is not reset
        assertEquals(FriendStore.AddResult.INVALID, s.add(null, "x"));
    }

    @Test
    void removedFriendCanBeAddedAgain() {
        FriendStore s = reopen();
        s.add(A, "Alex");
        s.remove(A);
        assertEquals(FriendStore.AddResult.ADDED, s.add(A, "Alex"));
        assertEquals(1, s.size());
    }

    @Test
    void duplicateUuidsInTheFileCollapseAndBadOnesAreDropped() throws IOException {
        Files.writeString(file(), """
            {"version":1,"friends":[
              {"uuid":"11111111-2222-3333-4444-555555555555","name":"Alex","color":"FF0000"},
              {"uuid":"11111111-2222-3333-4444-555555555555","name":"Other","color":"00FF00"},
              {"uuid":"AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEEE","name":"Bob","color":"zzz"},
              {"uuid":"not-a-uuid","name":"Broken"},
              {"name":"NoUuid"},
              5, null, "text"
            ]}""");
        FriendStore s = reopen();
        assertEquals(2, s.size());
        assertEquals("Alex", s.find(A).name);
        assertEquals("FF0000", s.find(A).color);
        assertNotNull(s.find(B)); // an upper-case UUID is the same player
        assertEquals(B.toString(), s.find(B).uuid);
        assertTrue(FriendStore.validHex(s.find(B).color)); // a bad colour is replaced
        assertFalse(s.recovered());
    }

    @Test
    void brokenFileIsKeptAsACopyAndTheListStartsEmpty() throws IOException {
        String garbage = "{ this is not json ";
        Files.writeString(file(), garbage);
        FriendStore s = reopen();
        assertEquals(0, s.size());
        assertTrue(s.recovered());
        try (Stream<Path> files = Files.list(dir)) {
            Path copy = files.filter(p -> p.getFileName().toString().contains(".broken-")).findFirst().orElseThrow();
            assertEquals(garbage, Files.readString(copy));
        }
        s.add(A, "Alex");
        assertTrue(s.save());
        assertEquals(1, reopen().size());
    }

    @Test
    void wrongTypesInTheFileDoNotCrash() throws IOException {
        Files.writeString(file(), "[1,2,3]");
        assertEquals(0, reopen().size());
        Files.writeString(file(), "{\"friends\":\"oops\",\"settings\":[1]}");
        FriendStore s = reopen();
        assertEquals(0, s.size());
        assertFalse(s.settings().enabled);
    }

    @Test
    void settingsOutOfRangeAreBroughtBack() throws IOException {
        Files.writeString(file(), "{\"settings\":{\"enabled\":true,\"size\":99,\"alpha\":-3}}");
        FriendStore s = reopen();
        assertTrue(s.settings().enabled);
        assertEquals(2f, s.settings().size);
        assertEquals(1f, s.settings().alpha);
    }

    @Test
    void uuidParsingIsStrict() {
        assertEquals(A, FriendStore.parseUuid(" 11111111-2222-3333-4444-555555555555 "));
        assertNull(FriendStore.parseUuid(null));
        assertNull(FriendStore.parseUuid(""));
        assertNull(FriendStore.parseUuid("not-a-uuid"));
        assertNull(FriendStore.parseUuid("11111111222233334444555555555555")); // no dashes
        assertNull(FriendStore.parseUuid("1-2-3-4-5"));
        assertNull(FriendStore.parseUuid("g1111111-2222-3333-4444-555555555555"));
    }

    @Test
    void namesAndColoursAreCleaned() {
        FriendStore s = reopen();
        s.add(A, "  Al\u0007ex  ");
        assertEquals("Alex", s.find(A).name);
        s.add(B, "x".repeat(100));
        assertEquals(FriendStore.MAX_NAME, s.find(B).name.length());
        assertFalse(s.setColor(A, "blue"));
        assertFalse(s.setColor(UUID.randomUUID(), "FFFFFF"));
        assertTrue(s.setColor(A, "#abcdef"));
        assertEquals("ABCDEF", s.find(A).color);
        assertFalse(s.rename(A, " "));
        assertTrue(s.rename(A, "Renamed"));
        assertFalse(s.rename(A, "Renamed"));
    }

    @Test
    void newFriendsGetDifferentColoursInTurn() {
        FriendStore s = reopen();
        s.add(A, "a");
        s.add(B, "b");
        assertFalse(s.find(A).color.equals(s.find(B).color));
    }

    @Test
    void saveLeavesNoTemporaryFile() throws IOException {
        FriendStore s = reopen();
        s.add(A, "Alex");
        assertTrue(s.save());
        assertTrue(s.save());
        try (Stream<Path> files = Files.list(dir)) {
            assertEquals(1, files.count());
        }
    }
}
