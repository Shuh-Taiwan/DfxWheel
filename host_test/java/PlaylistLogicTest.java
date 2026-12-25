import com.js.dfxplay.PlaylistLogic;

import java.util.Arrays;
import java.util.List;

/**
 * Host test for repeat-scope calculation: folder tree / loose /
 * all boundaries, wrap behaviour, and old-value migration.
 * Playlist layout used below:
 *   0 loose, 1 A/root, 2 A/sub, 3 A/sub/deep, 4 loose, 5 B/root
 */
public class PlaylistLogicTest {
    private static int checks = 0;
    private static int failures = 0;

    private static void expect(String label, Object actual, Object expected) {
        checks++;
        if (!expected.equals(actual)) {
            failures++;
            System.out.println("FAIL " + label + ": expected " + expected
                    + " got " + actual);
        }
    }

    public static void main(String[] args) {
        List<String> groups = Arrays.asList("", "A", "A", "A", "", "B");
        int off = PlaylistLogic.REPEAT_OFF;
        int folder = PlaylistLogic.REPEAT_FOLDER;
        int all = PlaylistLogic.REPEAT_ALL;
        int one = PlaylistLogic.REPEAT_ONE;

        // Scope membership.
        expect("folder A scope", PlaylistLogic.scopeIndices(groups, 2, folder),
                Arrays.asList(1, 2, 3));
        expect("folder loose scope", PlaylistLogic.scopeIndices(groups, 4, folder),
                Arrays.asList(0, 4));
        expect("folder B scope", PlaylistLogic.scopeIndices(groups, 5, folder),
                Arrays.asList(5));
        expect("all scope", PlaylistLogic.scopeIndices(groups, 2, all),
                Arrays.asList(0, 1, 2, 3, 4, 5));
        expect("off scope", PlaylistLogic.scopeIndices(groups, 2, off),
                Arrays.asList(0, 1, 2, 3, 4, 5));

        // Folder repeat wraps inside the whole tree, never leaves it.
        expect("folder auto next", PlaylistLogic.stepIndex(groups, 1, folder, 1, false), 2);
        expect("folder auto wrap", PlaylistLogic.stepIndex(groups, 3, folder, 1, false), 1);
        expect("folder manual prev wrap", PlaylistLogic.stepIndex(groups, 1, folder, -1, true), 3);
        expect("folder loose wrap", PlaylistLogic.stepIndex(groups, 4, folder, 1, false), 0);
        expect("folder single loops", PlaylistLogic.stepIndex(groups, 5, folder, 1, false), 5);

        // All repeat cycles everything, folders included.
        expect("all auto wrap", PlaylistLogic.stepIndex(groups, 5, all, 1, false), 0);
        expect("all manual prev wrap", PlaylistLogic.stepIndex(groups, 0, all, -1, true), 5);

        // Off: automatic stops at playlist end, manual still wraps.
        expect("off auto next", PlaylistLogic.stepIndex(groups, 4, off, 1, false), 5);
        expect("off auto stop", PlaylistLogic.stepIndex(groups, 5, off, 1, false), -1);
        expect("off manual wrap", PlaylistLogic.stepIndex(groups, 5, off, 1, true), 0);
        expect("off scope end", PlaylistLogic.isScopeEnd(groups, 5, off), true);
        expect("off not end", PlaylistLogic.isScopeEnd(groups, 4, off), false);

        // One: step logic uses full scope (manual next still moves).
        expect("one manual next", PlaylistLogic.stepIndex(groups, 2, one, 1, true), 3);

        // Old stored values migrate: 0->off, 1->all, 2->one.
        expect("migrate 0", PlaylistLogic.migrateOldRepeat(0), off);
        expect("migrate 1", PlaylistLogic.migrateOldRepeat(1), all);
        expect("migrate 2", PlaylistLogic.migrateOldRepeat(2), one);
        expect("migrate junk", PlaylistLogic.migrateOldRepeat(99), off);

        System.out.println("PlaylistLogicTest: " + (checks - failures)
                + "/" + checks + " passed");
        if (failures > 0) {
            System.exit(1);
        }
    }
}
