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
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import org.omegat.gui.editor.SegmentMetadataGutter.Column;
import org.omegat.util.Preferences;
import org.omegat.util.TestPreferencesInitializer;

/**
 * The font size of single metadata columns: steps, limits, the width that
 * grows with the font, and the place of the setting in exported and project
 * layouts.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class SegmentMetadataFontStepTest {

    @Before
    public void setUp() throws Exception {
        TestPreferencesInitializer.init();
    }

    @Test
    public void stepsChangeOneColumnOnly() {
        assertTrue(SegmentMetadataGutter.changeFontStep(Column.ID, 2, 14));
        assertEquals(2, Column.ID.getFontStep());
        assertEquals(0, Column.AUTHOR.getFontStep());
        assertTrue(SegmentMetadataGutter.changeFontStep(Column.ID, -3, 14));
        assertEquals(-1, Column.ID.getFontStep());
    }

    @Test
    public void stepsStayWithinLimits() {
        SegmentMetadataGutter.changeFontStep(Column.ID, 100, 14);
        assertEquals(SegmentMetadataGutter.MAX_FONT_STEP, Column.ID.getFontStep());
        assertFalse("no change beyond the limit", SegmentMetadataGutter.changeFontStep(Column.ID, 1, 14));
        Preferences.setPreference(Column.ID.getFontKey(), -99);
        assertEquals("a hand-edited value is clamped", SegmentMetadataGutter.MIN_FONT_STEP,
                Column.ID.getFontStep());
    }

    @Test
    public void textColumnsKeepTheEditorFont() {
        for (Column column : Column.values()) {
            if (column.isText()) {
                assertFalse(SegmentMetadataGutter.changeFontStep(column, 1, 14));
                assertEquals(0, column.getFontStep());
            }
        }
    }

    @Test
    public void chosenWidthGrowsWithTheFont() {
        Preferences.setPreference(Column.ID.getWidthKey(), 60);
        // gutter font 12 pt at editor size 14; +3 makes it 15 pt
        SegmentMetadataGutter.changeFontStep(Column.ID, 3, 14);
        assertEquals(75, Preferences.getPreferenceDefault(Column.ID.getWidthKey(), 0));
        SegmentMetadataGutter.changeFontStep(Column.ID, -3, 14);
        assertEquals(60, Preferences.getPreferenceDefault(Column.ID.getWidthKey(), 0));
    }

    @Test
    public void automaticWidthStaysAutomatic() {
        SegmentMetadataGutter.changeFontStep(Column.ID, 4, 14);
        assertEquals(0, Preferences.getPreferenceDefault(Column.ID.getWidthKey(), 0));
    }

    @Test
    public void fontStepsAreLayoutSettings() {
        assertEquals("0", SegmentMetadataConfigDialog.defaultPreferences().get(Column.ID.getFontKey()));
        for (Column column : Column.values()) {
            assertEquals(!column.isText(),
                    SegmentMetadataConfigDialog.defaultPreferences().containsKey(column.getFontKey()));
        }
        assertEquals(String.valueOf(SegmentMetadataGutter.MAX_FONT_STEP),
                SegmentMetadataConfigDialog.sanitizeImportedValue(Column.ID.getFontKey(), "500"));
        assertEquals("0", SegmentMetadataConfigDialog.sanitizeImportedValue(Column.ID.getFontKey(), "x"));
    }

    @Test
    public void projectLayoutCarriesTheFontSteps() {
        SegmentMetadataGutter.changeFontStep(Column.ID, 3, 14);
        String content = ProjectEditorLayout.serializeCurrent();
        assertTrue(content.contains(Column.ID.getFontKey() + " = 3"));
        Preferences.setPreference(Column.ID.getFontKey(), 0);
        ProjectEditorLayout.applyToPreferences(content);
        assertEquals(3, Column.ID.getFontStep());
    }

    @Test
    public void stepTextShowsTheSign() {
        assertEquals("\u00B10", SegmentMetadataConfigDialog.fontStepText(0));
        assertEquals("+2", SegmentMetadataConfigDialog.fontStepText(2));
        assertEquals("\u22123", SegmentMetadataConfigDialog.fontStepText(-3));
    }
}
