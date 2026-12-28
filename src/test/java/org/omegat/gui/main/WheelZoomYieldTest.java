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

import java.awt.event.InputEvent;
import java.awt.event.MouseWheelEvent;

import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JRootPane;

import org.junit.Test;

/**
 * The application-wide wheel zoom leaves the wheel to components that zoom
 * their own content.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class WheelZoomYieldTest {

    @Test
    public void markedComponentAndItsChildrenZoomThemselves() {
        JPanel root = new JPanel(null);
        root.setBounds(0, 0, 300, 100);
        JPanel own = new JPanel(null);
        own.setBounds(0, 0, 100, 100);
        own.putClientProperty(MainWindow.OWN_WHEEL_ZOOM, Boolean.TRUE);
        JPanel child = new JPanel();
        child.setBounds(10, 10, 50, 50);
        own.add(child);
        JPanel other = new JPanel();
        other.setBounds(150, 0, 100, 100);
        root.add(own);
        root.add(other);

        assertTrue("over the marked component", MainWindow.zoomsItself(wheel(root, 80, 80)));
        assertTrue("inside it", MainWindow.zoomsItself(wheel(root, 20, 20)));
        assertFalse("elsewhere the global zoom applies", MainWindow.zoomsItself(wheel(root, 200, 50)));
    }

    @Test
    public void worksThroughARootPaneAndIgnoresHiddenComponents() {
        JRootPane rootPane = new JRootPane();
        rootPane.setBounds(0, 0, 300, 100);
        JPanel content = new JPanel(null);
        rootPane.setContentPane(content);
        rootPane.doLayout();
        rootPane.getLayeredPane().doLayout();
        content.setBounds(0, 0, 300, 100);
        JPanel own = new JPanel(null);
        own.setBounds(0, 0, 100, 100);
        own.putClientProperty(MainWindow.OWN_WHEEL_ZOOM, Boolean.TRUE);
        content.add(own);

        assertTrue(MainWindow.zoomsItself(wheel(rootPane, 50, 50)));
        own.setVisible(false);
        assertFalse("a hidden component does not take the wheel", MainWindow.zoomsItself(wheel(rootPane, 50, 50)));
    }

    @Test
    public void onlyBooleanTrueMarks() {
        JPanel root = new JPanel(null);
        root.setBounds(0, 0, 100, 100);
        root.putClientProperty(MainWindow.OWN_WHEEL_ZOOM, "true");
        assertFalse(MainWindow.zoomsItself(wheel(root, 50, 50)));
    }

    private static MouseWheelEvent wheel(JComponent source, int x, int y) {
        return new MouseWheelEvent(source, MouseWheelEvent.MOUSE_WHEEL, 0, InputEvent.META_DOWN_MASK, x, y, 0,
                false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, 1);
    }
}
