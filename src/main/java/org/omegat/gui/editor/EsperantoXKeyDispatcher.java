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

import java.awt.KeyEventDispatcher;
import java.awt.KeyboardFocusManager;
import java.awt.event.KeyEvent;
import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.swing.JPasswordField;
import javax.swing.JTable;
import javax.swing.event.CaretListener;
import javax.swing.event.UndoableEditEvent;
import javax.swing.event.UndoableEditListener;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.Document;
import javax.swing.text.JTextComponent;
import javax.swing.text.StyledDocument;
import javax.swing.undo.CompoundEdit;

import org.jspecify.annotations.Nullable;

/**
 * Esperanto x method in every text field of the application: search,
 * dialogs, glossary, editable combo boxes, table cells being edited. The
 * editor keeps its own handling ({@link EditorTextArea3}) with protected tags;
 * password fields are left alone. A conversion is one undo step and never
 * leaves the field shorter in between, so listeners and validators see no
 * flicker. Keys the dispatcher converts do not reach the field's own
 * {@code keyTyped} listeners.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public final class EsperantoXKeyDispatcher implements KeyEventDispatcher {

    private static final AtomicBoolean INSTALLED = new AtomicBoolean();

    /**
     * Field of the last conversion, held weakly so a closed dialog can go;
     * together with {@link #convertedAt} it allows cxx → cx.
     */
    private WeakReference<JTextComponent> convertedIn = new WeakReference<>(null);
    private int convertedAt = -1;
    private final CaretListener caretWatch = e -> {
        // Any caret move away from the converted letter, by key, mouse or
        // program, ends the chance to restore it.
        if (e.getDot() != convertedAt + 1) {
            forget();
        }
    };

    EsperantoXKeyDispatcher() {
    }

    /**
     * Register the dispatcher once with the keyboard focus manager.
     */
    public static void install() {
        if (INSTALLED.compareAndSet(false, true)) {
            EsperantoXKeyDispatcher dispatcher = new EsperantoXKeyDispatcher();
            KeyboardFocusManager manager = KeyboardFocusManager.getCurrentKeyboardFocusManager();
            manager.addKeyEventDispatcher(dispatcher);
            manager.addPropertyChangeListener("permanentFocusOwner", e -> dispatcher.forget());
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getID() != KeyEvent.KEY_TYPED) {
            return false;
        }
        JTextComponent field = target(e);
        return field != null && apply(field, e);
    }

    /**
     * @return the text field the key goes to: the focus owner, or the cell
     *         editor of a table being edited, which gets its keys from the
     *         table without holding the focus
     */
    private static @Nullable JTextComponent target(KeyEvent e) {
        Object source = e.getComponent();
        if (source instanceof JTable && ((JTable) source).isEditing()) {
            source = ((JTable) source).getEditorComponent();
        }
        if (!(source instanceof JTextComponent) || source instanceof EditorTextArea3
                || source instanceof JPasswordField) {
            return null;
        }
        return (JTextComponent) source;
    }

    /**
     * Apply the x method to a key typed into a text field.
     *
     * @return true if the key was consumed
     */
    boolean apply(JTextComponent field, KeyEvent e) {
        char typed = e.getKeyChar();
        boolean mayRestore = convertedIn.get() == field;
        int lastAt = convertedAt;
        forget();
        if (!EsperantoXInput.isTrigger(typed) || (e.getModifiersEx() & ~KeyEvent.SHIFT_DOWN_MASK) != 0
                || !field.isEditable() || !field.isEnabled()
                || field.getSelectionStart() != field.getSelectionEnd() || !isActive()) {
            return false;
        }
        int caret = field.getCaretPosition();
        if (caret < 1) {
            return false;
        }
        Document doc = field.getDocument();
        char previous;
        try {
            previous = doc.getText(caret - 1, 1).charAt(0);
        } catch (BadLocationException ex) {
            return false;
        }
        String replacement = mayRestore && lastAt == caret - 1 ? EsperantoXInput.restore(previous, typed) : null;
        if (replacement == null) {
            replacement = EsperantoXInput.accent(previous);
        }
        if (replacement == null || !replace(doc, caret - 1, replacement)) {
            return false;
        }
        field.setCaretPosition(caret - 1 + replacement.length());
        if (replacement.length() == 1) {
            convertedIn = new WeakReference<>(field);
            convertedAt = caret - 1;
            field.addCaretListener(caretWatch);
        }
        e.consume();
        return true;
    }

    private static boolean isActive() {
        try {
            return EsperantoXInput.isActive();
        } catch (RuntimeException ex) {
            // e.g. a dialog before the core is up: type the x as usual
            return false;
        }
    }

    /**
     * Replace the character at offset: insert first, then remove, so the
     * text is never shorter in between, with the document's undo listeners
     * getting both changes as one edit and without touching the selection.
     *
     * @return false if a document filter refused the change, which is then
     *         left undone
     */
    private static boolean replace(Document doc, int offset, String replacement) {
        UndoableEditListener[] listeners = doc instanceof AbstractDocument abstractDoc
                ? abstractDoc.getUndoableEditListeners()
                : new UndoableEditListener[0];
        CompoundEdit edit = new CompoundEdit();
        UndoableEditListener collector = e -> edit.addEdit(e.getEdit());
        for (UndoableEditListener l : listeners) {
            doc.removeUndoableEditListener(l);
        }
        doc.addUndoableEditListener(collector);
        boolean done = false;
        try {
            AttributeSet attrs = doc instanceof StyledDocument styled
                    ? styled.getCharacterElement(offset).getAttributes()
                    : null;
            int length = doc.getLength();
            doc.insertString(offset + 1, replacement, attrs);
            if (doc.getLength() == length + replacement.length()) {
                doc.remove(offset, 1);
                done = doc.getLength() == length + replacement.length() - 1
                        && doc.getText(offset, replacement.length()).equals(replacement);
                if (!done) {
                    edit.end();
                    edit.undo();
                }
            }
        } catch (BadLocationException | RuntimeException ex) {
            done = false;
        } finally {
            doc.removeUndoableEditListener(collector);
            for (UndoableEditListener l : listeners) {
                doc.addUndoableEditListener(l);
            }
        }
        if (done) {
            edit.end();
            UndoableEditEvent event = new UndoableEditEvent(doc, edit);
            for (UndoableEditListener l : listeners) {
                l.undoableEditHappened(event);
            }
        }
        return done;
    }

    private void forget() {
        JTextComponent field = convertedIn.get();
        if (field != null) {
            field.removeCaretListener(caretWatch);
        }
        convertedIn = new WeakReference<>(null);
        convertedAt = -1;
    }
}
