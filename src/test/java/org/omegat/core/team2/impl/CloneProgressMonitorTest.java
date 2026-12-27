/**************************************************************************
 OmegaT - Computer Assisted Translation (CAT) tool
          with fuzzy matching, translation memory, keyword search,
          glossaries, and translation leveraging into updated projects.

 Copyright (C) 2026 Stephan Pakebusch
               Home page: https://www.omegat.org/
               Support center: https://omegat.org/support

 This file is part of OmegaT.

 OmegaT is free software: you can redistribute it and/or modify
 it under the terms of the GNU General Public License as published by
 the Free Software Foundation, either version 3 of the License, or
 (at your option) any later version.

 OmegaT is distributed in the hope that it will be useful,
 but WITHOUT ANY WARRANTY; without even the implied warranty of
 MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 GNU General Public License for more details.

 You should have received a copy of the GNU General Public License
 along with this program.  If not, see <https://www.gnu.org/licenses/>.
 **************************************************************************/

package org.omegat.core.team2.impl;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.jgit.lib.ProgressMonitor;
import org.junit.Test;

/**
 * Status bar messages of {@link CloneProgressMonitor}.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class CloneProgressMonitorTest {

    private static final String URL = "https://example.org/repo.git";

    private final List<String> keys = new ArrayList<>();
    private final List<Object[]> params = new ArrayList<>();
    private long now;

    private CloneProgressMonitor monitor() {
        return new CloneProgressMonitor(URL, (k, p) -> {
            keys.add(k);
            params.add(p);
        }, () -> now, false);
    }

    @Test
    public void showsPercentOfKnownTotal() {
        CloneProgressMonitor m = monitor();
        m.beginTask("Receiving objects", 200);
        now += CloneProgressMonitor.INTERVAL_MS;
        m.update(50);
        assertEquals(CloneProgressMonitor.MESSAGE_KEY, keys.get(1));
        assertArrayEquals(new Object[] { URL, "Receiving objects", 25, 50, 200 }, params.get(1));
    }

    @Test
    public void showsCountWhenTotalIsUnknown() {
        CloneProgressMonitor m = monitor();
        m.beginTask("Counting objects", ProgressMonitor.UNKNOWN);
        now += CloneProgressMonitor.INTERVAL_MS;
        m.update(7);
        assertEquals(CloneProgressMonitor.MESSAGE_KEY_UNKNOWN_TOTAL, keys.get(1));
        assertArrayEquals(new Object[] { URL, "Counting objects", 7 }, params.get(1));
    }

    @Test
    public void throttlesFrequentUpdates() {
        CloneProgressMonitor m = monitor();
        m.beginTask("Receiving objects", 1000);
        for (int i = 0; i < 100; i++) {
            m.update(1);
        }
        assertEquals("only the task start is shown within one interval", 1, keys.size());
        now += CloneProgressMonitor.INTERVAL_MS;
        m.update(1);
        assertEquals(2, keys.size());
        assertEquals(101, params.get(1)[3]);
    }

    @Test
    public void newTaskAndTaskEndAreAlwaysShown() {
        CloneProgressMonitor m = monitor();
        m.beginTask("Receiving objects", 10);
        m.update(3);
        m.endTask();
        m.beginTask("Resolving deltas", 4);
        assertEquals(3, keys.size());
        assertArrayEquals(new Object[] { URL, "Receiving objects", 100, 10, 10 }, params.get(1));
        assertArrayEquals(new Object[] { URL, "Resolving deltas", 0, 0, 4 }, params.get(2));
    }

    @Test
    public void percentNeverExceedsHundred() {
        CloneProgressMonitor m = monitor();
        m.beginTask("Updating references", 2);
        now += CloneProgressMonitor.INTERVAL_MS;
        m.update(5);
        assertEquals(100, params.get(1)[2]);
    }

    @Test
    public void credentialsInTheUrlAreNotShown() {
        CloneProgressMonitor m = new CloneProgressMonitor("https://oauth2:secret-token@git.example/team.git",
                (k, p) -> params.add(p), () -> now, false);
        m.beginTask("Receiving objects", 1);
        assertEquals("https://git.example/team.git", params.get(0)[0]);
        assertEquals("https://git.example/team.git",
                CloneProgressMonitor.withoutCredentials("https://user@git.example/team.git"));
        assertEquals("https://git.example/team.git",
                CloneProgressMonitor.withoutCredentials("https://git.example/team.git"));
    }

    @Test
    public void consoleModeShowsOnlyTaskStartsAndEnds() {
        CloneProgressMonitor m = new CloneProgressMonitor(URL, (k, p) -> keys.add(k), () -> now, true);
        m.beginTask("Receiving objects", 100);
        for (int i = 0; i < 10; i++) {
            now += CloneProgressMonitor.INTERVAL_MS;
            m.update(10);
        }
        m.endTask();
        m.finish();
        assertEquals(2, keys.size());
    }

    @Test
    public void finishReplacesProgressWithDoneNote() {
        CloneProgressMonitor m = monitor();
        m.beginTask("Receiving objects", 1);
        m.finish();
        assertEquals(CloneProgressMonitor.MESSAGE_KEY_DONE, keys.get(keys.size() - 1));
    }

    @Test
    public void clearEmptiesTheStatusBar() {
        CloneProgressMonitor m = monitor();
        m.beginTask("Receiving objects", 1);
        m.clear();
        assertEquals("", keys.get(keys.size() - 1));
    }

    @Test
    public void credentialsAreStrippedFromAllUrlForms() {
        String[][] cases = {
            { "https://u:p@host/r.git", "https://host/r.git" },
            { "HTTPS://U:P@Host/r.git", "HTTPS://Host/r.git" },
            { "https://user:pa/ss@host/repo.git", "https://host/repo.git" },
            { "https://u:p@s%s@host/r", "https://host/r" },
            { "https://u:p%40x@host:8443/r.git", "https://host:8443/r.git" },
            { "ssh://git:secret@host:2222/~/r.git", "ssh://host:2222/~/r.git" },
            { "https://host/r.git", "https://host/r.git" },
            { "file:///tmp/r.git", "file:///tmp/r.git" },
        };
        for (String[] c : cases) {
            String shown = CloneProgressMonitor.withoutCredentials(c[0]);
            assertFalse(c[0] + " leaks: " + shown, shown.contains("p@") || shown.contains("secret")
                    || shown.contains("pa/ss") || shown.contains(":P@"));
            assertEquals(c[1], shown);
        }
    }

    @Test
    public void neverCancels() {
        assertFalse(monitor().isCancelled());
    }
}
