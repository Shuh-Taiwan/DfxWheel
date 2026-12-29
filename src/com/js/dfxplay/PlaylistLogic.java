package com.js.dfxplay;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure repeat-scope logic (no Android dependencies, host-testable).
 *
 * Repeat modes cycle Off -> Folder -> All -> One. Folder scope is
 * the current track's big folder including all its subfolders:
 * when a parent folder containing several album folders was
 * imported as one tree, the first path segment names the big
 * folder, so playback never crosses into a sibling big folder.
 * A track at the imported root (no folder segment) scopes to the
 * whole imported tree. Loose tracks (group id "") form a group of
 * their own. All/Off/One scope is the entire playlist.
 */
public final class PlaylistLogic {
    public static final int REPEAT_OFF = 0;
    public static final int REPEAT_FOLDER = 1;
    public static final int REPEAT_ALL = 2;
    public static final int REPEAT_ONE = 3;

    private PlaylistLogic() {
    }

    /** Maps a pre-1.0.7 stored value (0 off / 1 all / 2 one). */
    public static int migrateOldRepeat(int oldValue) {
        switch (oldValue) {
            case 1:
                return REPEAT_ALL;
            case 2:
                return REPEAT_ONE;
            default:
                return REPEAT_OFF;
        }
    }

    /** First folder segment of a relative path, or "" at the root. */
    private static String bigFolder(String relPath) {
        if (relPath == null) {
            return "";
        }
        String path = relPath.replace('\\', '/');
        while (path.startsWith("/")) {
            path = path.substring(1);
        }
        int slash = path.indexOf('/');
        return slash > 0 ? path.substring(0, slash) : "";
    }

    /**
     * Indices (in playlist order) that next/previous/shuffle may
     * move within for the given mode and current track.
     */
    public static List<Integer> scopeIndices(List<String> groupIds,
                                             List<String> relPaths,
                                             int currentIndex, int mode) {
        List<Integer> scope = new ArrayList<>();
        boolean folderScope = mode == REPEAT_FOLDER
                && currentIndex >= 0 && currentIndex < groupIds.size();
        String group = folderScope ? groupIds.get(currentIndex) : null;
        String big = folderScope && !group.isEmpty()
                ? bigFolder(relPaths.get(currentIndex)) : "";
        for (int i = 0; i < groupIds.size(); i++) {
            if (!folderScope) {
                scope.add(i);
            } else if (group.equals(groupIds.get(i))
                    && (big.isEmpty()
                            || big.equals(bigFolder(relPaths.get(i))))) {
                scope.add(i);
            }
        }
        return scope;
    }

    /**
     * Next index for a manual or automatic step of {@code delta}
     * (+1 / -1) inside the scope, wrapping at the scope boundary.
     * Returns -1 when playback should stop instead: automatic step
     * past the end with repeat off. Manual steps always wrap.
     */
    public static int stepIndex(List<String> groupIds,
                                List<String> relPaths, int currentIndex,
                                int mode, int delta, boolean manual) {
        List<Integer> scope = scopeIndices(groupIds, relPaths,
                currentIndex, mode);
        if (scope.isEmpty()) {
            return -1;
        }
        int pos = scope.indexOf(currentIndex);
        if (pos < 0) {
            return delta >= 0 ? scope.get(0) : scope.get(scope.size() - 1);
        }
        int nextPos = pos + delta;
        if (nextPos >= scope.size()) {
            if (!manual && mode == REPEAT_OFF) {
                return -1;
            }
            nextPos = 0;
        } else if (nextPos < 0) {
            nextPos = scope.size() - 1;
        }
        return scope.get(nextPos);
    }

    /** True when an automatic advance should stop (repeat off, end). */
    public static boolean isScopeEnd(List<String> groupIds,
                                     List<String> relPaths,
                                     int currentIndex, int mode) {
        List<Integer> scope = scopeIndices(groupIds, relPaths,
                currentIndex, mode);
        return !scope.isEmpty()
                && scope.get(scope.size() - 1) == currentIndex;
    }
}
