package com.js.dfxplay;

/**
 * Pure placement rules for imports (design decision, corrected in
 * 1.1.0 after his worked example): where a newly
 * imported folder or file lands is decided by the current playlist
 * selection, never by guessing from filesystem paths and never by
 * asking in a dialog.
 *
 * Selection is described by the selected node's group and a path P:
 *   - folder node: P = the folder's dir path inside its group
 *     ("" for a top-level imported folder);
 *   - track: P = the dir path containing the track ("" for a loose
 *     track or a track directly in a top-level folder).
 *
 * The landing parent is P itself, inside the selected group:
 *   - selected folder -> the import goes INSIDE that folder: a
 *     folder becomes its subfolder, a file lands directly in it
 *     (top-level folder selected: P = "" = that folder's root);
 *   - selected track -> the import lands at the track's own level,
 *     beside it in the same containing dir (loose track: the
 *     outermost level).
 * No selection lands at the outermost level.
 */
public final class ImportPlacementLogic {
    public static final int SELECT_NONE = 0;
    public static final int SELECT_FOLDER = 1;
    public static final int SELECT_TRACK = 2;

    /** Where an import lands: groupId "" = outermost level. */
    public static final class Placement {
        public final String groupId;
        /** Dir inside the group the new item sits under; "" = root. */
        public final String parentPath;

        Placement(String groupId, String parentPath) {
            this.groupId = groupId;
            this.parentPath = parentPath;
        }
    }

    private ImportPlacementLogic() {
    }

    public static Placement compute(int selectionKind, String groupId,
                                    String path) {
        if (selectionKind == SELECT_NONE || groupId == null
                || groupId.isEmpty()) {
            return new Placement("", "");
        }
        // Inside the selected folder / beside the selected track:
        // the landing parent dir is P itself ("" = group root).
        return new Placement(groupId, path == null ? "" : path);
    }

    /** "A/B/C" -> "A/B"; "A" -> ""; "" -> "". */
    public static String parentOf(String path) {
        if (path == null) {
            return "";
        }
        int slash = path.lastIndexOf('/');
        return slash < 0 ? "" : path.substring(0, slash);
    }

    /** Dir containing a track: "Sub/01.mp3" -> "Sub"; "01.mp3" -> "". */
    public static String containingDir(String relPath) {
        return parentOf(relPath);
    }
}
