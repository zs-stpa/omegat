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

import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultCaret;
import javax.swing.text.DocumentFilter;
import javax.swing.text.JTextComponent;
import javax.swing.undo.UndoManager;

import org.junit.Before;
import org.junit.Test;

import org.omegat.util.TestPreferencesInitializer;

/**
 * The x method in text fields outside the editor.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class EsperantoXKeyDispatcherTest {

    private EsperantoXKeyDispatcher dispatcher;

    @Before
    public void setUp() throws Exception {
        TestPreferencesInitializer.init();
        EsperantoXInput.setMode(EsperantoXInput.Mode.ON);
        dispatcher = new EsperantoXKeyDispatcher();
    }

    @Test
    public void convertsInAnyTextField() {
        assertEquals("ĉĝĥĵŝŭ ĈŬ", type(new JTextField(), "cxgxhxjxsxux CXUx"));
    }

    @Test
    public void secondXRestoresAndThirdIsPlain() {
        assertEquals("cx", type(new JTextField(), "cxx"));
        assertEquals("cxx", type(new JTextField(), "cxxx"));
    }

    @Test
    public void otherKeyEndsTheChanceToRestore() {
        JTextField field = new JTextField();
        type(field, "cx");
        press(field, KeyEvent.VK_LEFT);
        press(field, KeyEvent.VK_RIGHT);
        assertEquals("ĉx", type(field, "x"));
    }

    @Test
    public void restoreOnlyInTheSameField() {
        JTextField first = new JTextField();
        JTextField second = new JTextField("ĉ");
        type(first, "cx");
        assertEquals("ĉx", type(second, "x"));
    }

    @Test
    public void conversionIsOneUndoStep() {
        JTextField field = new JTextField();
        UndoManager undo = new UndoManager();
        field.getDocument().addUndoableEditListener(undo);
        assertEquals("ĉ", type(field, "cx"));
        undo.undo();
        assertEquals("c", field.getText());
        undo.redo();
        assertEquals("ĉ", field.getText());
    }

    @Test
    public void listenersNeverSeeAShorterText() {
        JTextField field = new JTextField("abc");
        List<Integer> lengths = new ArrayList<>();
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                lengths.add(e.getDocument().getLength());
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                lengths.add(e.getDocument().getLength());
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
            }
        });
        assertEquals("abĉ", type(field, "x"));
        assertTrue("no flicker below the old length: " + lengths, lengths.stream().allMatch(n -> n >= 3));
    }

    @Test
    public void caretMoveByMouseEndsTheChanceToRestore() {
        JTextField field = new JTextField();
        type(field, "acx");
        field.setCaretPosition(0);
        field.setCaretPosition(2);
        assertEquals("aĉx", type(field, "x"));
    }

    @Test
    public void shortcutsWithXAreNotTouched() {
        JTextField field = new JTextField("c");
        field.setCaretPosition(1);
        KeyEvent e = new KeyEvent(field, KeyEvent.KEY_TYPED, System.currentTimeMillis(),
                KeyEvent.CTRL_DOWN_MASK, KeyEvent.VK_UNDEFINED, 'x');
        assertFalse(dispatcher.dispatchKeyEvent(e));
        assertEquals("c", field.getText());
    }

    @Test
    public void leavesPasswordsAndReadOnlyFieldsAlone() {
        assertEquals("cx", new String(((JPasswordField) typed(new JPasswordField(), "cx")).getPassword()));
        JTextField readOnly = new JTextField("c");
        readOnly.setEditable(false);
        readOnly.setCaretPosition(1);
        assertEquals("not consumed, so the field ignores it as usual", "c", type(readOnly, "x"));
    }

    @Test
    public void inactiveModeTypesPlainX() {
        EsperantoXInput.setMode(EsperantoXInput.Mode.OFF);
        assertEquals("cx", type(new JTextField(), "cx"));
    }

    @Test
    public void refusedInsertTypesPlainX() {
        JTextField field = new JTextField();
        ((AbstractDocument) field.getDocument()).setDocumentFilter(new DocumentFilter() {
            @Override
            public void insertString(FilterBypass fb, int offset, String text, AttributeSet attrs)
                    throws BadLocationException {
                if (text.indexOf('ĉ') < 0) {
                    super.insertString(fb, offset, text, attrs);
                }
            }

            @Override
            public void replace(FilterBypass fb, int offset, int length, String text, AttributeSet attrs)
                    throws BadLocationException {
                if (text.indexOf('ĉ') < 0) {
                    super.replace(fb, offset, length, text, attrs);
                }
            }
        });
        assertEquals("cx", type(field, "cx"));
    }

    @Test
    public void refusedRemovalIsRolledBackAndTypesPlainX() {
        JTextField field = new JTextField();
        UndoManager undo = new UndoManager();
        field.getDocument().addUndoableEditListener(undo);
        ((AbstractDocument) field.getDocument()).setDocumentFilter(new DocumentFilter() {
            @Override
            public void remove(FilterBypass fb, int offset, int length) {
                // keeps every character, like a field guarding its content
            }
        });
        assertEquals("cx", type(field, "cx"));
        undo.undo();
        assertEquals("the rolled back attempt leaves no undo step", "c", field.getText());
    }

    private String type(JTextComponent field, String keys) {
        return typed(field, keys).getText();
    }

    /**
     * Type like the focus manager does: the dispatcher first, the field only
     * when the dispatcher did not consume the key.
     */
    private JTextComponent typed(JTextComponent field, String keys) {
        // Off the event thread the caret follows insertions only like this.
        ((DefaultCaret) field.getCaret()).setUpdatePolicy(DefaultCaret.ALWAYS_UPDATE);
        field.setCaretPosition(field.getDocument().getLength());
        for (char c : keys.toCharArray()) {
            press(field, KeyEvent.getExtendedKeyCodeForChar(c));
            KeyEvent e = new KeyEvent(field, KeyEvent.KEY_TYPED, System.currentTimeMillis(),
                    Character.isUpperCase(c) ? KeyEvent.SHIFT_DOWN_MASK : 0, KeyEvent.VK_UNDEFINED, c);
            if (!dispatcher.dispatchKeyEvent(e) && field.isEditable()) {
                field.replaceSelection(String.valueOf(c));
            }
        }
        return field;
    }

    private void press(JTextComponent field, int keyCode) {
        dispatcher.dispatchKeyEvent(new KeyEvent(field, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0,
                keyCode, KeyEvent.CHAR_UNDEFINED));
        if (keyCode == KeyEvent.VK_LEFT) {
            field.setCaretPosition(field.getCaretPosition() - 1);
        } else if (keyCode == KeyEvent.VK_RIGHT) {
            field.setCaretPosition(field.getCaretPosition() + 1);
        }
    }
}
