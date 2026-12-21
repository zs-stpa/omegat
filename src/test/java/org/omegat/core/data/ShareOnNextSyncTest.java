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

package org.omegat.core.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.Map;

import org.junit.Test;

/**
 * The marks for sharing a team setting with the next sync and how they and a
 * quiet team value decide a project load.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class ShareOnNextSyncTest {

    private static final String A = "/projects/a\t";
    private static final String B = "/projects/b\t";

    @Test
    public void marksRoundTripPerProject() {
        String stored = RealProject.writeShareMarks("", A, Map.of("editor_layout", "ab12", "filters", "-"));
        stored = RealProject.writeShareMarks(stored, B, Map.of("segmentation", "cd34"));
        assertEquals(Map.of("editor_layout", "ab12", "filters", "-"), RealProject.readShareMarks(stored, A));
        assertEquals(Map.of("segmentation", "cd34"), RealProject.readShareMarks(stored, B));
    }

    @Test
    public void writingOneProjectKeepsTheOthers() {
        String stored = RealProject.writeShareMarks("", A, Map.of("editor_layout", "-"));
        stored = RealProject.writeShareMarks(stored, B, Map.of("filters", "-"));
        stored = RealProject.writeShareMarks(stored, A, Map.of());
        assertTrue(RealProject.readShareMarks(stored, A).isEmpty());
        assertEquals(Map.of("filters", "-"), RealProject.readShareMarks(stored, B));
    }

    @Test
    public void projectPrefixMustMatchWholly() {
        String stored = RealProject.writeShareMarks("", "/projects/ab\t", Map.of("filters", "-"));
        assertTrue(RealProject.readShareMarks(stored, A).isEmpty());
    }

    @Test
    public void oldestMarksGoBeyondTheLimit() {
        String stored = "";
        for (int i = 0; i < 250; i++) {
            stored = RealProject.writeShareMarks(stored, "/p" + i + "\t", Map.of("k", "-"));
        }
        assertTrue(RealProject.readShareMarks(stored, "/p0\t").isEmpty());
        assertEquals(Map.of("k", "-"), RealProject.readShareMarks(stored, "/p249\t"));
    }

    @Test
    public void fingerprintTellsValuesApart() {
        assertEquals("-", RealProject.valueFingerprint(null));
        assertNotEquals(RealProject.valueFingerprint("a"), RealProject.valueFingerprint("b"));
    }

    @Test
    public void currentMarkKeepsTheLocalChange() {
        assertQuiet("mine", resolve(RealProject.ShareMark.CURRENT, false, "mine", "team", true));
        assertQuiet(null, resolve(RealProject.ShareMark.CURRENT, false, null, "team", true));
    }

    @Test
    public void staleMarkAsksEvenForQuietSettings() {
        RealProject.SettingResolution state = resolve(RealProject.ShareMark.STALE, true, "mine", "team", true);
        assertEquals("team", state.effective);
        assertTrue("both sides changed", state.asks);
        assertEquals("mine", state.supersededLocal);
    }

    @Test
    public void quietTeamValueReplacesWithoutAsking() {
        assertQuiet("team", resolve(RealProject.ShareMark.NONE, true, "mine", "team", true));
    }

    @Test
    public void quietSettingKeepsALocalFileTheTeamDoesNotCarry() {
        assertQuiet("mine", resolve(RealProject.ShareMark.NONE, true, "mine", "mine", false));
    }

    @Test
    public void quietSettingFollowsARemovalByTheTeam() {
        assertQuiet(null, resolve(RealProject.ShareMark.NONE, true, "mine", null, false));
    }

    @Test
    public void otherSettingsStillAsk() {
        RealProject.SettingResolution state = resolve(RealProject.ShareMark.NONE, false, "mine", "team", true);
        assertEquals("team", state.effective);
        assertTrue(state.asks);
        assertEquals("mine", state.supersededLocal);
    }

    @Test
    public void offlineIgnoresMarks() {
        RealProject.SettingResolution state = RealProject.resolveSettingForLoad(RealProject.ShareMark.CURRENT,
                true, "mine", "checkout", false, false);
        assertQuiet("checkout", state);
    }

    private static RealProject.SettingResolution resolve(RealProject.ShareMark mark, boolean quiet,
            String preSync, String postSync, boolean teamCarries) {
        return RealProject.resolveSettingForLoad(mark, quiet, preSync, postSync, teamCarries, true);
    }

    private static void assertQuiet(String effective, RealProject.SettingResolution state) {
        assertEquals(effective, state.effective);
        assertFalse(state.asks);
    }
}
