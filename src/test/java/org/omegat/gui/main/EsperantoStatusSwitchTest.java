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

package org.omegat.gui.main;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.awt.event.MouseEvent;
import java.io.InputStream;
import java.util.Properties;

import javax.swing.JLabel;
import javax.swing.SwingUtilities;

import org.junit.Test;

import org.omegat.core.TestCore;
import org.omegat.gui.editor.EsperantoXInput;

/**
 * The status bar switch of the Esperanto x method appears only where it
 * matters and does not vanish under the mouse.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class EsperantoStatusSwitchTest extends TestCore {

    @Test
    public void switchFollowsTheModeAndStaysAfterAClick() throws Exception {
        MainWindowStatusBarController controller = new MainWindowStatusBarController();
        JLabel label = controller.getUI().esperantoLabel;
        // no project, automatic mode: nothing to show
        assertFalse(label.isVisible());

        EsperantoXInput.setMode(EsperantoXInput.Mode.ON);
        SwingUtilities.invokeAndWait(() -> { });
        assertTrue("always on changes typing everywhere", label.isVisible());

        // a click from ON goes to OFF, which would hide it
        SwingUtilities.invokeAndWait(() -> label.dispatchEvent(new MouseEvent(label,
                MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false, MouseEvent.BUTTON1)));
        SwingUtilities.invokeAndWait(() -> { });
        assertTrue(EsperantoXInput.getMode() == EsperantoXInput.Mode.OFF);
        assertTrue("it stays under the mouse", label.isVisible());

        EsperantoXInput.setMode(EsperantoXInput.Mode.AUTO);
        SwingUtilities.invokeAndWait(() -> { });
        assertTrue("still until the next project event", label.isVisible());
    }

    @Test
    public void hiddenAlwaysWinsOverAClick() throws Exception {
        MainWindowStatusBarController controller = new MainWindowStatusBarController();
        JLabel label = controller.getUI().esperantoLabel;
        EsperantoXInput.setMode(EsperantoXInput.Mode.ON);
        SwingUtilities.invokeAndWait(() -> label.dispatchEvent(new MouseEvent(label,
                MouseEvent.MOUSE_CLICKED, 0, 0, 1, 1, 1, false, MouseEvent.BUTTON1)));
        SwingUtilities.invokeAndWait(() -> { });
        assertTrue(label.isVisible());
        EsperantoXInput.setMode(EsperantoXInput.Mode.HIDDEN);
        SwingUtilities.invokeAndWait(() -> { });
        assertFalse("hidden on purpose", label.isVisible());
    }

    @Test
    public void everyModeHasItsTexts() throws Exception {
        Properties english = load("/org/omegat/Bundle.properties");
        Properties german = load("/org/omegat/Bundle_de.properties");
        for (EsperantoXInput.Mode mode : EsperantoXInput.Mode.values()) {
            for (String key : new String[] { "MW_EO_X_INPUT_TOOLTIP_" + mode.name(),
                    "MW_OPTIONSMENU_EO_X_INPUT_" + mode.name() }) {
                assertTrue(key, english.containsKey(key));
                assertTrue(key + " (de)", german.containsKey(key));
            }
        }
    }

    private static Properties load(String resource) throws Exception {
        Properties properties = new Properties();
        try (InputStream in = EsperantoStatusSwitchTest.class.getResourceAsStream(resource)) {
            properties.load(in);
        }
        return properties;
    }
}
