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
import static org.junit.Assume.assumeFalse;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.awt.event.KeyEvent;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import javax.swing.JFrame;
import javax.swing.SwingUtilities;

import org.junit.BeforeClass;
import org.junit.Test;

import org.omegat.core.CoreEvents;
import org.omegat.core.TestCore;
import org.omegat.core.TestCoreInitializer;
import org.omegat.core.data.EntryKey;
import org.omegat.core.data.PrepareTMXEntry;
import org.omegat.core.data.ProjectProperties;
import org.omegat.core.data.ProjectTMX;
import org.omegat.core.data.ProtectedPart;
import org.omegat.core.data.RealProject;
import org.omegat.core.data.SourceTextEntry;
import org.omegat.core.data.TestCoreState;
import org.omegat.core.events.IProjectEventListener;
import org.omegat.core.segmentation.SRX;
import org.omegat.core.segmentation.Segmenter;
import org.omegat.gui.main.ConsoleWindow;
import org.omegat.gui.main.IMainMenu;
import org.omegat.gui.main.IMainWindow;
import org.omegat.tokenizer.DefaultTokenizer;
import org.omegat.tokenizer.ITokenizer;
import org.omegat.tokenizer.LuceneEnglishTokenizer;
import org.omegat.util.Language;
import org.omegat.util.Preferences;

import com.vlsolutions.swing.docking.Dockable;

/**
 * Typing into the editor with the Esperanto x method: keys go through
 * {@link EditorTextArea3#processKeyEvent} like real keystrokes.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class EditorEsperantoXInputTest extends TestCore {

    private static final String TAG = "%s";

    private EditorController editorController;
    private String undoneTo;

    @BeforeClass
    public static void setUpBeforeClass() {
        assumeFalse("Skipping test: headless environment", GraphicsEnvironment.isHeadless());
    }

    @Test
    public void convertsEachLetterInAnEsperantoProject() throws Exception {
        open("en", "eo");
        assertEquals("ĉĝĥĵŝŭ", type("cxgxhxjxsxux"));
    }

    @Test
    public void keepsCaseOfTheLetter() throws Exception {
        open("en", "eo");
        assertEquals("ĈĜŬ ĉ", type("CXGxUX cX"));
    }

    @Test
    public void secondXRestoresPlainLetter() throws Exception {
        open("en", "eo");
        assertEquals("cx", type("cxx"));
        assertEquals("cxĉ", type("cxxcx").substring(2));
    }

    @Test
    public void thirdXIsJustAnX() throws Exception {
        open("en", "eo");
        assertEquals("cxx", type("cxxx"));
    }

    @Test
    public void otherLettersAndSegmentStartStayUnchanged() throws Exception {
        open("en", "eo");
        assertEquals("xax ex", type("xax ex"));
    }

    @Test
    public void directlyTypedAccentIsNotRestored() throws Exception {
        open("en", "eo");
        assertEquals("ŝx", type("ŝx"));
    }

    @Test
    public void autoModeAppliesToSourceLanguageToo() throws Exception {
        open("eo", "de");
        assertEquals("ĉu", type("cxu"));
    }

    @Test
    public void autoModeIsOffForOtherLanguages() throws Exception {
        open("en", "pl");
        assertEquals("cx", type("cx"));
    }

    @Test
    public void onModeWorksForOtherLanguages() throws Exception {
        EsperantoXInput.setMode(EsperantoXInput.Mode.ON);
        open("en", "pl");
        assertEquals("ĉ", type("cx"));
    }

    @Test
    public void switchShowsOnlyWhereItMatters() throws Exception {
        open("en", "pl");
        assertFalse("automatic without Esperanto", EsperantoXInput.isSwitchShown());
        EsperantoXInput.setMode(EsperantoXInput.Mode.OFF);
        assertFalse("off without Esperanto", EsperantoXInput.isSwitchShown());
        EsperantoXInput.setMode(EsperantoXInput.Mode.ON);
        assertTrue("always on changes typing everywhere", EsperantoXInput.isSwitchShown());
        EsperantoXInput.setMode(EsperantoXInput.Mode.OFF);
        open("en", "eo");
        assertTrue("off in an Esperanto project", EsperantoXInput.isSwitchShown());
        EsperantoXInput.setMode(EsperantoXInput.Mode.AUTO);
        assertTrue(EsperantoXInput.isSwitchShown());
        EsperantoXInput.setMode(EsperantoXInput.Mode.HIDDEN);
        assertFalse("hidden even in an Esperanto project", EsperantoXInput.isSwitchShown());
        assertFalse("and off", EsperantoXInput.isActive());
    }

    @Test
    public void offModeIgnoresEsperantoProjects() throws Exception {
        EsperantoXInput.setMode(EsperantoXInput.Mode.OFF);
        open("en", "eo");
        assertEquals("cx", type("cx"));
    }

    @Test
    public void selectionIsReplacedNormally() throws Exception {
        open("en", "eo");
        type("ac");
        SwingUtilities.invokeAndWait(() -> {
            EditorTextArea3 editor = editorController.editor;
            int end = editor.getOmDocument().getTranslationStart() + 2;
            editor.select(end - 1, end);
        });
        assertEquals("ax", type("x"));
    }

    @Test
    public void lastCharacterOfAProtectedTagIsNotConverted() throws Exception {
        open("en", "eo", "Valoro " + TAG);
        assertEquals("Valoro " + TAG + "x", type("x"));
        assertEquals("typing goes on normally", "Valoro " + TAG + "xa", type("a"));
    }

    @Test
    public void protectedTagStaysIntactWithTagEditingAllowed() throws Exception {
        Preferences.setPreference(Preferences.ALLOW_TAG_EDITING, true);
        open("en", "eo", "Valoro " + TAG);
        assertEquals("Valoro " + TAG + "x", type("x"));
    }

    @Test
    public void conversionIsOneUndoStep() throws Exception {
        open("en", "eo");
        type("ab");
        type("cx");
        assertEquals("abĉ", type(""));
        SwingUtilities.invokeAndWait(() -> editorController.editor.undoManager.undo());
        assertEquals("one undo step leads back to the plain letter", "abc", undoneTo);
    }

    @Test
    public void caretMoveEndsTheRestoreChance() throws Exception {
        open("en", "eo");
        type("cx");
        SwingUtilities.invokeAndWait(() -> {
            EditorTextArea3 editor = editorController.editor;
            int caret = editor.getCaretPosition();
            editor.setCaretPosition(caret - 1);
            editor.setCaretPosition(caret);
        });
        assertEquals("ĉx", type("x"));
    }

    private void open(String source, String target) throws Exception {
        open(source, target, null);
    }

    private void open(String source, String target, String translation) throws Exception {
        TestCoreState.getInstance().setSegmenter(new Segmenter(SRX.getDefault()));
        File root = Files.createTempDirectory("omegat-eo-x").toFile();
        ProjectProperties props = new ProjectProperties(root);
        props.setSourceLanguage(new Language(source));
        props.setTargetLanguage(new Language(target));
        props.setSourceTokenizer(LuceneEnglishTokenizer.class);
        props.setTargetTokenizer(DefaultTokenizer.class);
        OneEntryProject project = new OneEntryProject(props);
        TestCoreState.getInstance().setProject(project);
        if (translation != null) {
            project.seed(translation);
        }
        CoreEvents.fireProjectChange(IProjectEventListener.PROJECT_CHANGE_TYPE.LOAD);
        long deadline = System.currentTimeMillis() + 5000;
        while ((editorController.editor.getOmDocument() == null
                || !editorController.editor.getOmDocument().isEditMode())
                && System.currentTimeMillis() < deadline) {
            try {
                SwingUtilities.invokeAndWait(() -> {
                });
                Thread.sleep(20);
            } catch (InterruptedException | InvocationTargetException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        SwingUtilities.invokeAndWait(() -> {
            EditorTextArea3 editor = editorController.editor;
            editor.setCaretPosition(translation == null ? editor.getOmDocument().getTranslationStart()
                    : editor.getOmDocument().getTranslationEnd());
            // the app resets the undo history when a segment is activated
            editor.undoManager.reset();
        });
    }

    /**
     * Type the characters as KEY_TYPED events at the caret.
     *
     * @return the active translation afterwards
     */
    private String type(String keys) throws Exception {
        String[] result = new String[1];
        SwingUtilities.invokeAndWait(() -> {
            EditorTextArea3 editor = editorController.editor;
            for (char c : keys.toCharArray()) {
                int mods = Character.isUpperCase(c) ? KeyEvent.SHIFT_DOWN_MASK : 0;
                editor.processKeyEvent(new KeyEvent(editor, KeyEvent.KEY_TYPED, System.currentTimeMillis(),
                        mods, KeyEvent.VK_UNDEFINED, c));
            }
            result[0] = editor.getOmDocument().extractTranslation();
        });
        return result[0];
    }

    @Override
    protected void initEditor(IMainWindow mainWindow) {
        // Undo hands its snapshot to replaceEditText, which needs the full
        // editor display; the test only records the restored text.
        editorController = new EditorController(mainWindow) {
            @Override
            public void replaceEditText(String text) {
                undoneTo = text;
            }
        };
        TestCoreInitializer.initEditor(editorController);
    }

    @Override
    protected IMainWindow getMainWindow() {
        final IMainMenu mainMenu = getMainMenu();
        return new ConsoleWindow() {
            @Override
            public void addDockable(Dockable pane) {
            }

            @Override
            public void displayErrorRB(Throwable ex, String errorKey, Object... params) {
            }

            @Override
            public Font getApplicationFont() {
                return new Font("Dialog", Font.PLAIN, 12);
            }

            @Override
            public JFrame getApplicationFrame() {
                return new JFrame();
            }

            @Override
            public void showLengthMessage(String messageText) {
            }

            @Override
            public void showProgressMessage(String messageText) {
            }

            @Override
            public IMainMenu getMainMenu() {
                return mainMenu;
            }
        };
    }

    private static final class OneEntryProject extends RealProject {

        private static final String SOURCE_FILE = "source.txt";
        private final List<FileInfo> files = new ArrayList<>();
        private final SourceTextEntry entry;

        OneEntryProject(ProjectProperties props) {
            super(props);
            FileInfo file = new FileInfo(SOURCE_FILE);
            ProtectedPart tag = new ProtectedPart();
            tag.setTextInSourceSegment(TAG);
            tag.setDetailsFromSourceFile(TAG);
            tag.setReplacementWordsCountCalculation("");
            tag.setReplacementUniquenessCalculation(TAG);
            tag.setReplacementMatchCalculation(TAG);
            entry = new SourceTextEntry(new EntryKey(SOURCE_FILE, "Value " + TAG, null, "", "", null), 1,
                    null, null, Collections.singletonList(tag));
            file.entries.add(entry);
            files.add(file);
        }

        void seed(String translation) {
            PrepareTMXEntry prep = new PrepareTMXEntry();
            prep.source = entry.getSrcText();
            prep.translation = translation;
            setTranslation(entry, prep, true, null);
        }

        @Override
        public List<FileInfo> getProjectFiles() {
            return files;
        }

        @Override
        public List<SourceTextEntry> getAllEntries() {
            return Collections.singletonList(entry);
        }

        @Override
        public ITokenizer getSourceTokenizer() {
            return new LuceneEnglishTokenizer();
        }

        @Override
        public ITokenizer getTargetTokenizer() {
            return new DefaultTokenizer();
        }

        @Override
        public Map<Language, ProjectTMX> getOtherTargetLanguageTMs() {
            return Collections.emptyMap();
        }

        @Override
        public boolean isProjectLoaded() {
            return true;
        }
    }
}
