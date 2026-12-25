import com.js.dfxplay.ImportPlacementLogic;
import com.js.dfxplay.ImportPlacementLogic.Placement;

/**
 * Host test for import placement by selection (1.0.9): selected
 * top-level folder / nested folder / track in top folder / track
 * in subfolder / loose track / no selection.
 */
public class ImportPlacementLogicTest {
    private static int checks = 0;
    private static int failures = 0;

    private static void expect(String label, Placement actual,
                               String groupId, String parentPath) {
        checks++;
        if (!groupId.equals(actual.groupId)
                || !parentPath.equals(actual.parentPath)) {
            failures++;
            System.out.println("FAIL " + label + ": expected (" + groupId
                    + ", " + parentPath + ") got (" + actual.groupId
                    + ", " + actual.parentPath + ")");
        }
    }

    public static void main(String[] args) {
        int none = ImportPlacementLogic.SELECT_NONE;
        int folder = ImportPlacementLogic.SELECT_FOLDER;
        int track = ImportPlacementLogic.SELECT_TRACK;

        // No selection -> outermost.
        expect("no selection", ImportPlacementLogic.compute(none, "", ""),
                "", "");
        expect("no selection ignores path",
                ImportPlacementLogic.compute(none, "A", "Sub"), "", "");

        // Selected folder: import goes INSIDE it (worked example:
        // select folder A, import folder B -> B nests
        // under A as a subfolder).
        expect("top folder", ImportPlacementLogic.compute(folder, "A", ""),
                "A", "");
        expect("subfolder", ImportPlacementLogic.compute(folder, "A", "Sub"),
                "A", "Sub");
        expect("nested folder",
                ImportPlacementLogic.compute(folder, "A", "Sub/Inner"),
                "A", "Sub/Inner");
        expect("deep folder",
                ImportPlacementLogic.compute(folder, "A", "A1/B2/C3"),
                "A", "A1/B2/C3");

        // Selected track: same level as the track, beside it.
        // P here is the containing dir (containingDir of relPath).
        expect("loose track", ImportPlacementLogic.compute(track, "", ""),
                "", "");
        expect("track in top folder",
                ImportPlacementLogic.compute(track, "A",
                        ImportPlacementLogic.containingDir("01.mp3")),
                "A", "");
        expect("track in subfolder",
                ImportPlacementLogic.compute(track, "A",
                        ImportPlacementLogic.containingDir("Sub/01.mp3")),
                "A", "Sub");
        expect("track in nested folder",
                ImportPlacementLogic.compute(track, "A",
                        ImportPlacementLogic.containingDir("Sub/Inner/01.mp3")),
                "A", "Sub/Inner");

        // Helpers.
        checks++;
        if (!"A/B".equals(ImportPlacementLogic.parentOf("A/B/C"))
                || !"".equals(ImportPlacementLogic.parentOf("A"))
                || !"".equals(ImportPlacementLogic.parentOf(""))) {
            failures++;
            System.out.println("FAIL parentOf");
        }

        System.out.println("ImportPlacementLogic: " + (checks - failures)
                + "/" + checks + " passed");
        if (failures > 0) {
            System.exit(1);
        }
    }
}
