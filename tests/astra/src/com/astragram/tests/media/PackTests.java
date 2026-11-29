package com.astragram.tests.media;

import com.astragram.core.media.MediaJobQueue;
import com.astragram.core.media.MediaPlanner;
import com.astragram.core.media.StickerPackModel;
import com.astragram.core.media.StickerTagStore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Assertion based tests for {@code com.astragram.core.media}.
 * Run: {@code java -cp <classes> com.astragram.tests.media.PackTests}
 */
public final class PackTests {

    private static int passed;
    private static int failed;

    private PackTests() {
    }

    public static void main(String[] args) {
        stickerTags();
        stickerPackValidation();
        mediaJobQueue();
        mediaPlanner();

        System.out.println();
        System.out.println("media: PASS " + passed + ", FAIL " + failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    /* ----------------------------------------------------------- sticker tags */

    private static void stickerTags() {
        StickerTagStore store = new StickerTagStore();
        check(store.isEmpty(), "new store empty");
        check(store.tags("nope").isEmpty(), "unknown sticker has no tags");
        check(store.findByTag("кот").isEmpty(), "search empty store");
        check(store.allTags().isEmpty(), "allTags empty store");
        check(store.serialize().contains("stickers"), "empty store serializes");

        store.setTags("s1", new HashSet<>(Arrays.asList("Кот", " милый ")));
        check(store.tags("s1").contains("кот"), "tags normalized lowercase");
        check(store.tags("s1").contains("милый"), "tags normalized trim");
        checkEquals(2, store.tags("s1").size(), "two tags stored");

        check(store.addTag("s1", "#Смешной"), "addTag with hash prefix");
        check(store.tags("s1").contains("смешной"), "hash prefix stripped");
        check(!store.addTag("s1", "смешной"), "duplicate tag rejected");
        check(!store.addTag(null, "x"), "addTag null id rejected");
        check(!store.addTag("s1", "  "), "blank tag rejected");

        check(store.removeTag("s1", "кот"), "removeTag existing");
        check(!store.removeTag("s1", "кот"), "removeTag missing");
        checkEquals(2, store.tags("s1").size(), "tags after removal");

        store.addTag("s2", "милый");
        checkEquals(Arrays.asList("s1", "s2"), store.findByTag("милый"), "findByTag sorted");
        checkEquals(Arrays.asList("милый", "смешной"), store.allTags(), "allTags sorted");
        checkEquals(Arrays.asList("s1", "s2"), store.stickerIds(), "stickerIds sorted");

        try {
            store.tags("s1").add("hack");
            check(false, "tags result is unmodifiable");
        } catch (UnsupportedOperationException expected) {
            check(true, "tags result is unmodifiable");
        }

        StickerTagStore copy = StickerTagStore.deserialize(store.serialize());
        checkEquals(store.stickerIds(), copy.stickerIds(), "roundtrip sticker ids");
        checkEquals(new ArrayList<>(store.tags("s1")), new ArrayList<>(copy.tags("s1")),
                "roundtrip tags");
        checkEquals(store.allTags(), copy.allTags(), "roundtrip allTags");

        String[] garbage = {null, "", "not-json", "[]", "{\"stickers\":42}",
                "{\"stickers\":{\"a\":[1,2]}}"};
        for (String value : garbage) {
            StickerTagStore parsed = StickerTagStore.deserialize(value);
            check(parsed.size() == 0, "garbage store empty: " + value);
        }
        StickerTagStore legacy = StickerTagStore.deserialize("{\"s3\":[\"тег\"]}");
        check(legacy.tags("s3").contains("тег"), "flat legacy format parsed");

        check(store.removeSticker("s2"), "removeSticker existing");
        check(!store.removeSticker("s2"), "removeSticker missing");
        store.setTags("s1", null);
        check(store.isEmpty(), "setTags null removes sticker");
        store.addTag("s9", "x");
        store.clear();
        check(store.isEmpty(), "clear store");
    }

    /* ---------------------------------------------------------- sticker packs */

    private static void stickerPackValidation() {
        StickerPackModel.Pack valid = new StickerPackModel.Pack(
                "Коты", "cats_pack", staticItems(3, 100L * 1024L, "static"));
        List<String> errors = StickerPackModel.validate(valid);
        check(errors.isEmpty(), "valid static pack accepted: " + errors);

        StickerPackModel.Pack validBlankType = new StickerPackModel.Pack(
                "Коты", "cats_pack",
                Arrays.asList(new StickerPackModel.Item("/a/cat.webp", "🐱", null, 1024L)));
        check(StickerPackModel.validate(validBlankType).isEmpty(), "blank type defaults static");

        check(!StickerPackModel.validate(null).isEmpty(), "null pack rejected");

        StickerPackModel.Pack emptyPack = new StickerPackModel.Pack(
                "Коты", "cats_pack", new ArrayList<StickerPackModel.Item>());
        checkContains(StickerPackModel.validate(emptyPack), "стикер", "empty pack rejected");

        StickerPackModel.Pack nullItems = new StickerPackModel.Pack("Коты", "cats_pack", null);
        checkContains(StickerPackModel.validate(nullItems), "стикер", "null items rejected");

        StickerPackModel.Pack tooManyStatic = new StickerPackModel.Pack(
                "Коты", "cats_pack", staticItems(121, 1024L, "static"));
        checkContains(StickerPackModel.validate(tooManyStatic), "120", "static limit 120");

        StickerPackModel.Pack tooManyAnimated = new StickerPackModel.Pack(
                "Анимация", "anim_pack", animatedItems(51));
        checkContains(StickerPackModel.validate(tooManyAnimated), "50", "animated limit 50");

        List<StickerPackModel.Item> videos = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            videos.add(new StickerPackModel.Item("/v/" + i + ".webm", "🎬", "video",
                    100L * 1024L));
        }
        StickerPackModel.Pack tooManyVideos = new StickerPackModel.Pack(
                "Видео", "video_pack", videos);
        checkContains(StickerPackModel.validate(tooManyVideos), "50", "video limit 50");

        List<StickerPackModel.Item> duplicate = staticItems(2, 1024L, "static");
        duplicate.get(1).filePath = duplicate.get(0).filePath;
        StickerPackModel.Pack dupPack = new StickerPackModel.Pack("Коты", "cats_pack", duplicate);
        checkContains(StickerPackModel.validate(dupPack), "Дубликат", "duplicate path rejected");

        List<StickerPackModel.Item> tooBig = staticItems(1, 1024L, "static");
        tooBig.get(0).size = StickerPackModel.MAX_STATIC_BYTES + 1;
        checkContains(StickerPackModel.validate(
                new StickerPackModel.Pack("Коты", "cats_pack", tooBig)), "лимит",
                "static size limit");

        List<StickerPackModel.Item> animatedBig = animatedItems(1);
        animatedBig.get(0).size = 100L * 1024L;
        checkContains(StickerPackModel.validate(
                new StickerPackModel.Pack("Анимация", "anim_pack", animatedBig)), "лимит",
                "animated size limit");

        StickerPackModel.Pack noTitle = new StickerPackModel.Pack(
                "  ", "cats_pack", staticItems(1, 1024L, "static"));
        checkContains(StickerPackModel.validate(noTitle), "название", "blank title rejected");

        StickerPackModel.Pack badShortName = new StickerPackModel.Pack(
                "Коты", "bad name!", staticItems(1, 1024L, "static"));
        checkContains(StickerPackModel.validate(badShortName), "Короткий идентификатор",
                "bad shortName rejected");

        List<StickerPackModel.Item> noEmoji = staticItems(1, 1024L, "static");
        noEmoji.get(0).emoji = " ";
        checkContains(StickerPackModel.validate(
                new StickerPackModel.Pack("Коты", "cats_pack", noEmoji)), "эмодзи",
                "missing emoji rejected");

        List<StickerPackModel.Item> mixed = staticItems(2, 1024L, "static");
        mixed.addAll(animatedItems(1));
        checkContains(StickerPackModel.validate(
                new StickerPackModel.Pack("Микс", "mix_pack", mixed)), "разных типов",
                "mixed types rejected");

        List<StickerPackModel.Item> badExtension = new ArrayList<>();
        badExtension.add(new StickerPackModel.Item("/a/fake.webm", "🐱", "static", 1024L));
        checkContains(StickerPackModel.validate(
                new StickerPackModel.Pack("Коты", "cats_pack", badExtension)), "расширение",
                "wrong extension rejected");

        List<StickerPackModel.Item> unknownType = new ArrayList<>();
        unknownType.add(new StickerPackModel.Item("/a/fake.webp", "🐱", "hologram", 1024L));
        checkContains(StickerPackModel.validate(
                new StickerPackModel.Pack("Коты", "cats_pack", unknownType)), "неизвестный тип",
                "unknown type rejected");

        List<StickerPackModel.Item> zeroSize = staticItems(1, 0L, "static");
        checkContains(StickerPackModel.validate(
                new StickerPackModel.Pack("Коты", "cats_pack", zeroSize)), "размер",
                "zero size rejected");

        List<StickerPackModel.Item> nullItem = new ArrayList<>();
        nullItem.add(null);
        checkContains(StickerPackModel.validate(
                new StickerPackModel.Pack("Коты", "cats_pack", nullItem)), "пустая запись",
                "null item rejected");

        checkEquals(120, StickerPackModel.maxItemsFor("static"), "maxItemsFor static");
        checkEquals(50, StickerPackModel.maxItemsFor("animated"), "maxItemsFor animated");
        checkEquals(50, StickerPackModel.maxItemsFor("video"), "maxItemsFor video");
        checkEquals(0, StickerPackModel.maxItemsFor("hologram"), "maxItemsFor unknown");
        checkEquals(StickerPackModel.MAX_STATIC_BYTES, StickerPackModel.maxBytesFor("static"),
                "maxBytesFor static");
        checkEquals(StickerPackModel.MAX_ANIMATED_BYTES, StickerPackModel.maxBytesFor("animated"),
                "maxBytesFor animated");
        checkEquals(StickerPackModel.MAX_VIDEO_BYTES, StickerPackModel.maxBytesFor("video"),
                "maxBytesFor video");
    }

    /* ----------------------------------------------------------- media queue */

    private static void mediaJobQueue() {
        MediaJobQueue queue = new MediaJobQueue();
        check(!queue.add(null), "add null rejected");

        MediaJobQueue.Job a = new MediaJobQueue.Job("a", "in1", "out1", "gif", 100L);
        check(queue.add(a), "add job a");
        check(!queue.add(new MediaJobQueue.Job("a", "in2", "out2", "gif", 200L)),
                "duplicate id rejected");
        check(queue.add(new MediaJobQueue.Job("b", "in2", "out2", "video", 200L)), "add job b");
        checkEquals(2, queue.size(), "queue size");
        checkEquals(2, queue.pendingCount(), "pending count");

        MediaJobQueue.Job started = queue.next();
        check(started != null && "a".equals(started.id), "next returns first job");
        check(started != null && started.state == MediaJobQueue.State.RUNNING, "next starts job");
        checkEquals(1, started == null ? 0 : started.attempts, "first attempt");
        check(!queue.complete("unknown"), "complete unknown rejected");
        check(queue.complete("a"), "complete a");
        check(queue.get("a").state == MediaJobQueue.State.DONE, "a done");

        MediaJobQueue.Job second = queue.next();
        check(second != null && "b".equals(second.id), "next returns b");
        check(queue.fail("b"), "fail b re-queues");
        check(queue.get("b").state == MediaJobQueue.State.QUEUED, "b queued for retry");
        checkEquals(1, queue.get("b").attempts, "b attempts 1");

        MediaJobQueue.Job retried = queue.next();
        check(retried != null && "b".equals(retried.id), "retry picked");
        checkEquals(2, retried == null ? 0 : retried.attempts, "b attempts 2");
        check(queue.fail("b"), "second fail accepted");
        check(queue.get("b").state == MediaJobQueue.State.FAILED, "b failed after 2 attempts");
        check(queue.next() == null, "no jobs left");
        checkEquals(0, queue.pendingCount(), "pending after failure");

        MediaJobQueue ordering = new MediaJobQueue();
        ordering.add(new MediaJobQueue.Job("j1", "i", "o", "t", 1L));
        ordering.add(new MediaJobQueue.Job("j2", "i", "o", "t", 2L));
        check("j1".equals(ordering.next().id), "ordering first job");
        check(ordering.fail("j1"), "fail j1");
        check("j2".equals(ordering.next().id), "retry goes to the back of the queue");
        check(ordering.complete("j2"), "complete j2");
        check("j1".equals(ordering.next().id), "j1 retried later");

        MediaJobQueue cancelling = new MediaJobQueue();
        cancelling.add(new MediaJobQueue.Job("c", "i", "o", "t", 1L));
        check(cancelling.cancel("c"), "cancel queued");
        check(cancelling.get("c").state == MediaJobQueue.State.CANCELLED, "cancelled state");
        check(!cancelling.cancel("c"), "cancel twice rejected");
        check(cancelling.next() == null, "cancelled job skipped");
        check(!cancelling.complete("c"), "complete cancelled rejected");
        cancelling.add(new MediaJobQueue.Job("d", "i", "o", "t", 2L));
        check(!cancelling.complete("d"), "complete queued rejected");
        check(!cancelling.fail("d"), "fail queued rejected");
        check(cancelling.cancel("d"), "cancel queued d");

        MediaJobQueue retrying = new MediaJobQueue();
        retrying.add(new MediaJobQueue.Job("r", "i", "o", "t", 1L));
        retrying.next();
        retrying.fail("r");
        retrying.next();
        retrying.fail("r");
        check(retrying.get("r").state == MediaJobQueue.State.FAILED, "r failed");
        check(retrying.retry("r"), "manual retry");
        check(retrying.get("r").state == MediaJobQueue.State.QUEUED, "r queued after manual retry");
        checkEquals(0, retrying.get("r").attempts, "manual retry resets attempts");

        MediaJobQueue withOutput = new MediaJobQueue();
        withOutput.add(new MediaJobQueue.Job("z", "in", null, "audio", 1L));
        withOutput.next();
        check(withOutput.complete("z", "out.mp4"), "complete with output");
        check("out.mp4".equals(withOutput.get("z").output), "output stored");

        MediaJobQueue snapshot = new MediaJobQueue();
        snapshot.add(new MediaJobQueue.Job("done", "i", "o", "gif", 1L));
        snapshot.next();
        snapshot.complete("done", "done.gif");
        snapshot.add(new MediaJobQueue.Job("broken", "i", "o", "video", 2L));
        snapshot.next();
        snapshot.fail("broken");
        snapshot.next();
        snapshot.fail("broken");
        check(snapshot.add(new MediaJobQueue.Job(null, "i", "o", "auto", 3L)), "auto id job added");
        String json = snapshot.serialize();
        MediaJobQueue restored = MediaJobQueue.deserialize(json);
        checkEquals(snapshot.size(), restored.size(), "queue roundtrip size");
        check(restored.get("done").state == MediaJobQueue.State.DONE, "roundtrip done state");
        check("done.gif".equals(restored.get("done").output), "roundtrip output");
        check(restored.get("broken").state == MediaJobQueue.State.FAILED, "roundtrip failed state");
        checkEquals(2, restored.get("broken").attempts, "roundtrip attempts");
        checkEquals(snapshot.pendingCount(), restored.pendingCount(), "roundtrip pending");

        MediaJobQueue autoIds = MediaJobQueue.deserialize(restored.serialize());
        MediaJobQueue.Job auto = new MediaJobQueue.Job();
        check(autoIds.add(auto), "auto id added after restore");
        check(auto.id != null && !auto.id.isEmpty(), "auto id generated");
        check(autoIds.get("job-1") != null, "auto id sequence starts at job-1");
        check(autoIds.add(new MediaJobQueue.Job()), "second auto id");

        String[] garbage = {null, "", "nope", "[]", "{\"jobs\":\"x\"}"};
        for (String value : garbage) {
            check(MediaJobQueue.deserialize(value).size() == 0, "garbage queue empty: " + value);
        }
        MediaJobQueue tolerant = MediaJobQueue.deserialize(
                "{\"jobs\":[{\"id\":\"x\",\"state\":\"BROKEN\",\"attempts\":99},"
                        + "{\"id\":\"x\",\"state\":\"DONE\"},{\"state\":\"DONE\"},42]}");
        checkEquals(1, tolerant.size(), "duplicate and invalid jobs skipped");
        check(tolerant.get("x").state == MediaJobQueue.State.QUEUED, "unknown state defaults queued");
        checkEquals(MediaJobQueue.MAX_ATTEMPTS, tolerant.get("x").attempts,
                "attempts clamped on import");

        MediaJobQueue clamped = new MediaJobQueue();
        MediaJobQueue.Job tooManyAttempts = new MediaJobQueue.Job("q", "i", "o", "t", 1L);
        tooManyAttempts.attempts = 9;
        clamped.add(tooManyAttempts);
        checkEquals(MediaJobQueue.MAX_ATTEMPTS, clamped.get("q").attempts, "attempts clamped on add");
    }

    /* --------------------------------------------------------- media planner */

    private static void mediaPlanner() {
        int[] plan = MediaPlanner.gifPlan(320, 240, 2_000_000L, 60);
        checkPlan(plan, "normal plan");
        check(Arrays.equals(plan, MediaPlanner.gifPlan(320, 240, 2_000_000L, 60)),
                "plan is deterministic");

        int[] maxPlan = MediaPlanner.gifPlan(320, 240, Long.MAX_VALUE, 60);
        checkPlan(maxPlan, "max budget plan");
        checkEquals(30, maxPlan[0], "max budget fps");
        checkEquals(100, maxPlan[1], "max budget scale");
        checkEquals(256, maxPlan[2], "max budget colors");

        int[] minPlan = MediaPlanner.gifPlan(320, 240, 1L, 60);
        checkPlan(minPlan, "min budget plan");
        checkEquals(MediaPlanner.MIN_FPS, minPlan[0], "min budget fps");
        checkEquals(MediaPlanner.MIN_SCALE_PERCENT, minPlan[1], "min budget scale");
        checkEquals(MediaPlanner.MIN_COLORS, minPlan[2], "min budget colors");

        int[] zeroPlan = MediaPlanner.gifPlan(320, 240, 0L, 60);
        checkPlan(zeroPlan, "zero budget plan");
        checkEquals(MediaPlanner.MIN_SCALE_PERCENT, zeroPlan[1], "zero budget minimal scale");

        int[] invalid = MediaPlanner.gifPlan(-1, 0, -10L, -5);
        checkPlan(invalid, "invalid inputs plan");
        checkEquals(MediaPlanner.MIN_SCALE_PERCENT, invalid[1], "invalid inputs minimal scale");

        int[] hugeDimensions = MediaPlanner.gifPlan(100000, 100000, 1_000_000L, 30);
        checkPlan(hugeDimensions, "huge dimensions plan");

        int[] smallBudget = MediaPlanner.gifPlan(320, 240, 150_000L, 120);
        int[] bigBudget = MediaPlanner.gifPlan(320, 240, 3_000_000L, 120);
        checkPlan(smallBudget, "small budget plan");
        checkPlan(bigBudget, "big budget plan");
        check(quality(smallBudget) <= quality(bigBudget), "smaller budget never increases quality");

        checkEquals(960_000L, MediaPlanner.estimateAudioBytes(60, 128), "audio 60s 128kbps");
        checkEquals(1000L, MediaPlanner.estimateAudioBytes(1, 8), "audio 1s 8kbps");
        checkEquals(144_000_000L, MediaPlanner.estimateAudioBytes(3600, 320), "audio one hour");
        checkEquals(0L, MediaPlanner.estimateAudioBytes(0, 128), "audio zero seconds");
        checkEquals(0L, MediaPlanner.estimateAudioBytes(-10, 128), "audio negative seconds");
        checkEquals(0L, MediaPlanner.estimateAudioBytes(60, 0), "audio zero kbps");
        checkEquals(Long.MAX_VALUE,
                MediaPlanner.estimateAudioBytes(Integer.MAX_VALUE, Integer.MAX_VALUE),
                "audio overflow saturates");
    }

    /* ---------------------------------------------------------------- helpers */

    private static List<StickerPackModel.Item> staticItems(int count, long size, String type) {
        List<StickerPackModel.Item> items = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            items.add(new StickerPackModel.Item("/stickers/cat_" + i + ".webp", "🐱", type,
                    size));
        }
        return items;
    }

    private static List<StickerPackModel.Item> animatedItems(int count) {
        List<StickerPackModel.Item> items = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            items.add(new StickerPackModel.Item("/stickers/anim_" + i + ".tgs", "✨", "animated",
                    10L * 1024L));
        }
        return items;
    }

    private static long quality(int[] plan) {
        return (long) plan[0] * plan[1] * plan[2];
    }

    private static void checkPlan(int[] plan, String message) {
        check(plan != null && plan.length == 3, message + ": array shape");
        if (plan == null || plan.length != 3) {
            return;
        }
        check(plan[0] >= MediaPlanner.MIN_FPS && plan[0] <= MediaPlanner.MAX_FPS,
                message + ": fps bounds " + plan[0]);
        check(plan[1] >= MediaPlanner.MIN_SCALE_PERCENT
                        && plan[1] <= MediaPlanner.MAX_SCALE_PERCENT,
                message + ": scale bounds " + plan[1]);
        check(plan[2] >= MediaPlanner.MIN_COLORS && plan[2] <= MediaPlanner.MAX_COLORS,
                message + ": colors bounds " + plan[2]);
        check((plan[2] & (plan[2] - 1)) == 0, message + ": colors power of two " + plan[2]);
    }

    private static void checkContains(List<String> messages, String expected, String message) {
        boolean found = false;
        if (messages != null) {
            for (String value : messages) {
                if (value != null && value.contains(expected)) {
                    found = true;
                    break;
                }
            }
        }
        if (found) {
            passed++;
        } else {
            failed++;
            System.out.println("  FAIL: " + message + " (no message containing «" + expected
                    + "» in " + messages + ")");
        }
    }

    private static void checkEquals(List<String> expected, List<String> actual, String message) {
        if (expected != null && expected.equals(actual)) {
            passed++;
        } else {
            failed++;
            System.out.println("  FAIL: " + message + " (expected " + expected + ", got "
                    + actual + ")");
        }
    }

    private static void check(boolean condition, String message) {
        if (condition) {
            passed++;
        } else {
            failed++;
            System.out.println("  FAIL: " + message);
        }
    }

    private static void checkEquals(long expected, long actual, String message) {
        if (expected == actual) {
            passed++;
        } else {
            failed++;
            System.out.println("  FAIL: " + message + " (expected " + expected + ", got "
                    + actual + ")");
        }
    }
}
