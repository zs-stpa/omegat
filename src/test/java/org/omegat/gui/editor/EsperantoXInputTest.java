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

package org.omegat.gui.editor;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;

import org.junit.Test;

import org.omegat.core.data.ProjectProperties;
import org.omegat.util.Language;
import org.omegat.util.TestPreferencesInitializer;

/**
 * Pure logic of the Esperanto x method.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class EsperantoXInputTest {

    @Test
    public void accentsAllSixLettersInBothCases() {
        String plain = "cghjsuCGHJSU";
        String accented = "ĉĝĥĵŝŭĈĜĤĴŜŬ";
        for (int i = 0; i < plain.length(); i++) {
            assertEquals(String.valueOf(accented.charAt(i)), EsperantoXInput.accent(plain.charAt(i)));
        }
    }

    @Test
    public void leavesOtherLettersAlone() {
        for (char c : "abdefiklmnoprtvxzĉŝ1 .".toCharArray()) {
            assertNull("no accent for '" + c + "'", EsperantoXInput.accent(c));
        }
    }

    @Test
    public void restoreGivesPlainLetterAndTypedX() {
        assertEquals("cx", EsperantoXInput.restore('ĉ', 'x'));
        assertEquals("cX", EsperantoXInput.restore('ĉ', 'X'));
        assertEquals("Ux", EsperantoXInput.restore('Ŭ', 'x'));
        assertNull(EsperantoXInput.restore('c', 'x'));
        assertNull(EsperantoXInput.restore('é', 'x'));
    }

    @Test
    public void onlyXTriggers() {
        assertTrue(EsperantoXInput.isTrigger('x'));
        assertTrue(EsperantoXInput.isTrigger('X'));
        assertFalse(EsperantoXInput.isTrigger('h'));
        assertFalse(EsperantoXInput.isTrigger('^'));
    }

    @Test
    public void modesCycleAutoOnOff() {
        assertEquals(EsperantoXInput.Mode.ON, EsperantoXInput.next(EsperantoXInput.Mode.AUTO));
        assertEquals(EsperantoXInput.Mode.OFF, EsperantoXInput.next(EsperantoXInput.Mode.ON));
        assertEquals(EsperantoXInput.Mode.AUTO, EsperantoXInput.next(EsperantoXInput.Mode.OFF));
        assertEquals("a click on a revealed hidden switch starts over", EsperantoXInput.Mode.AUTO,
                EsperantoXInput.next(EsperantoXInput.Mode.HIDDEN));
    }

    @Test
    public void modeChangesReachTheListeners() throws Exception {
        TestPreferencesInitializer.init();
        int[] calls = new int[1];
        EsperantoXInput.Mode[] seen = new EsperantoXInput.Mode[1];
        EsperantoXInput.addModeListener(() -> {
            calls[0]++;
            seen[0] = EsperantoXInput.getMode();
        });
        EsperantoXInput.setMode(EsperantoXInput.Mode.OFF);
        assertEquals(EsperantoXInput.Mode.OFF, EsperantoXInput.getMode());
        EsperantoXInput.setMode(EsperantoXInput.Mode.ON);
        assertEquals("menu and status bar learn of every change", 2, calls[0]);
        assertEquals("the new mode is stored when they hear of it", EsperantoXInput.Mode.ON, seen[0]);
    }

    @Test
    public void esperantoProjectOnEitherSide() {
        assertTrue(EsperantoXInput.isEsperantoProject(props("en", "eo")));
        assertTrue(EsperantoXInput.isEsperantoProject(props("eo", "de")));
        assertTrue(EsperantoXInput.isEsperantoProject(props("EN-US", "EO")));
        assertFalse(EsperantoXInput.isEsperantoProject(props("en", "pl")));
        assertFalse(EsperantoXInput.isEsperantoProject(null));
    }

    private static ProjectProperties props(String source, String target) {
        ProjectProperties p = new ProjectProperties(new File(System.getProperty("java.io.tmpdir")));
        p.setSourceLanguage(new Language(source));
        p.setTargetLanguage(new Language(target));
        return p;
    }
}
