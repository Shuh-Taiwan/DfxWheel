import com.js.dfxplay.PlaylistLogic;

import java.util.Arrays;
import java.util.List;

/**
 * Host test for repeat-scope calculation: big-folder boundaries
 * inside one import, subfolders, root tracks, loose tracks,
 * separate groups, wrap behaviour, and old-value migration.
 * Playlist layout used below (group / relPath):
 *   0 loose, 1 G/root.mp3, 2 G/Album1/a.mp3,
 *   3 G/Album1/disc/b.mp3, 4 G/Album2/c.mp3,
 *   5 G/Album2/deep/d.mp3, 6 loose, 7 H/Album1/e.mp3,
 *   8 H/root2.mp3
 * G is one import whose parent held two big folders Album1 and
 * Album2; H is a separate import that also contains an Album1.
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
        List<String> groups = Arrays.asList(
                "", "G", "G", "G", "G", "G", "", "H", "H");
        List<String> rels = Arrays.asList(
                "loose1.mp3", "root.mp3", "Album1/a.mp3",
                "Album1/disc/b.mp3", "Album2/c.mp3",
                "Album2/deep/d.mp3", "loose2.mp3", "Album1/e.mp3",
                "root2.mp3");
        int off = PlaylistLogic.REPEAT_OFF;
        int folder = PlaylistLogic.REPEAT_FOLDER;
        int all = PlaylistLogic.REPEAT_ALL;
        int one = PlaylistLogic.REPEAT_ONE;

        // Sibling big folders under one import never cross.
        expect("Album1 scope", PlaylistLogic.scopeIndices(groups, rels, 2, folder),
                Arrays.asList(2, 3));
        expect("Album1 subfolder scope",
                PlaylistLogic.scopeIndices(groups, rels, 3, folder),
                Arrays.asList(2, 3));
        expect("Album2 scope", PlaylistLogic.scopeIndices(groups, rels, 5, folder),
                Arrays.asList(4, 5));
        expect("Album1 auto next into subfolder",
                PlaylistLogic.stepIndex(groups, rels, 2, folder, 1, false), 3);
        expect("Album1 auto wrap, no jump to Album2",
                PlaylistLogic.stepIndex(groups, rels, 3, folder, 1, false), 2);
        expect("Album2 auto wrap, no jump to Album1",
                PlaylistLogic.stepIndex(groups, rels, 5, folder, 1, false), 4);
        expect("Album1 manual prev wrap",
                PlaylistLogic.stepIndex(groups, rels, 2, folder, -1, true), 3);
        expect("Album1 scope end",
                PlaylistLogic.isScopeEnd(groups, rels, 3, folder), true);
        expect("Album1 not scope end",
                PlaylistLogic.isScopeEnd(groups, rels, 2, folder), false);

        // Root track scopes to the whole imported tree.
        expect("root scope whole tree",
                PlaylistLogic.scopeIndices(groups, rels, 1, folder),
                Arrays.asList(1, 2, 3, 4, 5));
        expect("root auto next",
                PlaylistLogic.stepIndex(groups, rels, 1, folder, 1, false), 2);

        // Separate import groups never cross, even with the same
        // big-folder name.
        expect("separate group Album1 scope",
                PlaylistLogic.scopeIndices(groups, rels, 7, folder),
                Arrays.asList(7));
        expect("separate group single loops",
                PlaylistLogic.stepIndex(groups, rels, 7, folder, 1, false), 7);
        expect("separate group root scope",
                PlaylistLogic.scopeIndices(groups, rels, 8, folder),
                Arrays.asList(7, 8));

        // Loose tracks form their own group.
        expect("loose scope", PlaylistLogic.scopeIndices(groups, rels, 6, folder),
                Arrays.asList(0, 6));
        expect("loose wrap",
                PlaylistLogic.stepIndex(groups, rels, 6, folder, 1, false), 0);

        // All/Off scope is the whole playlist.
        expect("all scope", PlaylistLogic.scopeIndices(groups, rels, 2, all),
                Arrays.asList(0, 1, 2, 3, 4, 5, 6, 7, 8));
        expect("off scope", PlaylistLogic.scopeIndices(groups, rels, 2, off),
                Arrays.asList(0, 1, 2, 3, 4, 5, 6, 7, 8));
        expect("all auto wrap",
                PlaylistLogic.stepIndex(groups, rels, 8, all, 1, false), 0);
        expect("all manual prev wrap",
                PlaylistLogic.stepIndex(groups, rels, 0, all, -1, true), 8);
        expect("off auto next",
                PlaylistLogic.stepIndex(groups, rels, 7, off, 1, false), 8);
        expect("off auto stop",
                PlaylistLogic.stepIndex(groups, rels, 8, off, 1, false), -1);
        expect("off manual wrap",
                PlaylistLogic.stepIndex(groups, rels, 8, off, 1, true), 0);
        expect("off scope end",
                PlaylistLogic.isScopeEnd(groups, rels, 8, off), true);
        expect("off not end",
                PlaylistLogic.isScopeEnd(groups, rels, 7, off), false);

        // One: step logic uses full scope (manual next still moves).
        expect("one manual next",
                PlaylistLogic.stepIndex(groups, rels, 2, one, 1, true), 3);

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
