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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

import org.junit.Before;
import org.junit.Test;

import org.omegat.core.TestCore;
import org.omegat.core.data.NotLoadedProject;
import org.omegat.core.data.ProjectProperties;
import org.omegat.core.data.TestCoreState;
import org.omegat.util.Preferences;

/**
 * The editor layout stored in a project: storing, following, changing,
 * leaving with and without the file, and getting the user's own layout
 * back.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class ProjectEditorLayoutTest extends TestCore {

    private ProjectProperties props;
    private final List<String> shared = new ArrayList<>();

    @Before
    public void openProject() throws Exception {
        File root = Files.createTempDirectory("omegat-layout").toFile();
        props = new ProjectProperties(root);
        Files.createDirectories(new File(props.getProjectInternal()).toPath());
        TestCoreState.getInstance().setProject(new NotLoadedProject() {
            @Override
            public boolean isProjectLoaded() {
                return true;
            }

            @Override
            public ProjectProperties getProjectProperties() {
                return props;
            }

            @Override
            public void shareProjectSettingOnNextSync(String key) {
                shared.add(key);
            }
        });
    }

    private File layoutFile() {
        return new File(props.getProjectInternal(), ProjectEditorLayout.FILE_NAME);
    }

    private static void userLayout(boolean gutter, boolean stacked) {
        Preferences.setPreference(Preferences.EDITOR_METADATA_GUTTER, gutter);
        Preferences.setPreference(Preferences.EDITOR_LAYOUT_STACKED, stacked);
    }

    private static boolean gutter() {
        return Preferences.isPreference(Preferences.EDITOR_METADATA_GUTTER);
    }

    @Test
    public void serializedLayoutRoundTrips() {
        userLayout(true, false);
        Preferences.setPreference(Preferences.EDITOR_METADATA_GUTTER_ORDER, "STATUS,ID");
        String content = ProjectEditorLayout.serializeCurrent();
        userLayout(false, true);
        Preferences.setPreference(Preferences.EDITOR_METADATA_GUTTER_ORDER, "");
        ProjectEditorLayout.applyToPreferences(content + "unknown_key = 1\n");
        assertTrue(gutter());
        assertFalse(Preferences.isPreferenceDefault(Preferences.EDITOR_LAYOUT_STACKED, true));
        assertEquals("STATUS,ID", Preferences.getPreference(Preferences.EDITOR_METADATA_GUTTER_ORDER));
        assertFalse("unknown keys are ignored", Preferences.existsPreference("unknown_key"));
    }

    @Test
    public void storingWritesTheFileFollowsItAndSharesIt() throws Exception {
        userLayout(true, false);
        ProjectEditorLayout.storeInProject();
        assertTrue(layoutFile().isFile());
        assertEquals(ProjectEditorLayout.serializeCurrent(),
                Files.readString(layoutFile().toPath(), StandardCharsets.UTF_8));
        assertEquals(ProjectEditorLayout.serializeCurrent(), props.getEditorLayout());
        assertTrue(ProjectEditorLayout.isActiveForProject());
        assertEquals(List.of(ProjectEditorLayout.KEY), shared);
    }

    @Test
    public void projectLayoutReplacesTheUsersOneUntilClose() {
        userLayout(true, false);
        String projectLayout = ProjectEditorLayout.serializeCurrent();
        userLayout(false, true);
        props.setEditorLayout(projectLayout);

        ProjectEditorLayout.activate();
        assertTrue("the project's layout is shown", gutter());

        ProjectEditorLayout.restoreUserLayout();
        assertFalse("closing brings the user's layout back", gutter());
        assertTrue(Preferences.isPreferenceDefault(Preferences.EDITOR_LAYOUT_STACKED, false));
    }

    @Test
    public void changesWhileFollowingGoToTheProjectNotToTheUser() throws Exception {
        userLayout(false, true);
        ProjectEditorLayout.storeInProject();
        shared.clear();
        userLayout(true, true);
        ProjectEditorLayout.updateProject();
        assertTrue(props.getEditorLayout().contains(Preferences.EDITOR_METADATA_GUTTER + " = true"));
        assertFalse("the file follows with the next project save",
                Files.readString(layoutFile().toPath(), StandardCharsets.UTF_8)
                        .contains(Preferences.EDITOR_METADATA_GUTTER + " = true"));
        assertEquals(List.of(ProjectEditorLayout.KEY), shared);

        ProjectEditorLayout.restoreUserLayout();
        assertFalse("the user's own layout is untouched", gutter());
    }

    @Test
    public void unchangedLayoutIsNotSharedAgain() throws Exception {
        ProjectEditorLayout.storeInProject();
        shared.clear();
        ProjectEditorLayout.updateProject();
        assertTrue(shared.isEmpty());
    }

    @Test
    public void changesWithoutProjectLayoutStayWithTheUser() throws Exception {
        userLayout(true, true);
        ProjectEditorLayout.updateProject();
        assertNull(props.getEditorLayout());
        assertFalse(layoutFile().exists());
        assertTrue(shared.isEmpty());
    }

    @Test
    public void leavingWithRemovalDeletesTheFileAndSharesTheRemoval() throws Exception {
        userLayout(false, true);
        ProjectEditorLayout.storeInProject();
        userLayout(true, true);
        ProjectEditorLayout.updateProject();
        shared.clear();

        ProjectEditorLayout.leaveProject(true);
        assertFalse(layoutFile().exists());
        assertNull(props.getEditorLayout());
        assertEquals(List.of(ProjectEditorLayout.KEY), shared);
        assertFalse("the user's layout is back", gutter());
        assertFalse(ProjectEditorLayout.isActiveForProject());
    }

    @Test
    public void leavingWithoutRemovalKeepsTheFileForOthers() throws Exception {
        // the team's layout shows the gutter, the user's own one does not
        userLayout(true, true);
        String teamLayout = ProjectEditorLayout.serializeCurrent();
        userLayout(false, true);
        props.setEditorLayout(teamLayout);
        ProjectEditorLayout.SETTING.saveStored(props, teamLayout);
        ProjectEditorLayout.activate();
        assertTrue(gutter());

        ProjectEditorLayout.leaveProject(false);
        assertTrue("the file stays for the others", layoutFile().isFile());
        assertTrue(ProjectEditorLayout.isIgnored(props));
        assertFalse(ProjectEditorLayout.isActiveForProject());
        assertTrue("nothing goes to the team", shared.isEmpty());

        ProjectEditorLayout.activate();
        assertFalse("an ignored project layout is not applied again", gutter());

        ProjectEditorLayout.storeInProject();
        assertFalse("checking again ends ignoring", ProjectEditorLayout.isIgnored(props));
        assertTrue(ProjectEditorLayout.isActiveForProject());
        assertTrue("the team's layout is followed again, not overwritten", gutter());
        assertEquals(teamLayout, props.getEditorLayout());
        assertEquals(teamLayout, Files.readString(layoutFile().toPath(), StandardCharsets.UTF_8));
    }

    @Test
    public void linesOfANewerVersionAreKept() throws Exception {
        props.setEditorLayout(ProjectEditorLayout.serializeCurrent() + "editor_future_option = 7\n");
        ProjectEditorLayout.activate();
        userLayout(true, true);
        ProjectEditorLayout.updateProject();
        assertTrue(props.getEditorLayout().contains("editor_future_option = 7"));
    }

    @Test
    public void keysMissingFromAnOlderFileGetDefaults() {
        userLayout(true, false);
        ProjectEditorLayout.applyToPreferences("# old\n" + Preferences.EDITOR_LAYOUT_STACKED + " = false\n");
        assertFalse("missing key falls back to its default", gutter());
        assertFalse(Preferences.isPreferenceDefault(Preferences.EDITOR_LAYOUT_STACKED, true));
    }

    @Test
    public void leadingSpacesSurviveTheFile() {
        Preferences.setPreference(Preferences.EDITOR_METADATA_GUTTER_ORDER, " lead");
        String content = ProjectEditorLayout.serializeCurrent();
        Preferences.setPreference(Preferences.EDITOR_METADATA_GUTTER_ORDER, "");
        ProjectEditorLayout.applyToPreferences(content);
        assertEquals(" lead", Preferences.getPreference(Preferences.EDITOR_METADATA_GUTTER_ORDER));
    }

    @Test
    public void teamLayoutIsTakenWithoutAQuestion() {
        assertTrue(ProjectEditorLayout.SETTING.isQuietTeamValue());
    }

    @Test
    public void userLayoutLeftAsideByACrashComesBack() {
        userLayout(false, true);
        String own = ProjectEditorLayout.serializeCurrent();
        // state after a crash: the project's layout in the preferences,
        // the user's own one still set aside
        Preferences.setPreference(Preferences.EDITOR_LAYOUT_USER_SNAPSHOT, own);
        userLayout(true, false);

        ProjectEditorLayout.restoreUserLayout();
        assertFalse(gutter());
        assertEquals("", Preferences.getPreferenceDefault(Preferences.EDITOR_LAYOUT_USER_SNAPSHOT, ""));
    }

    @Test
    public void teamSettingCarriesTheLayoutFile() throws Exception {
        assertEquals(List.of("omegat/" + ProjectEditorLayout.FILE_NAME),
                ProjectEditorLayout.SETTING.storagePaths(props));
        assertTrue(ProjectEditorLayout.SETTING.isFileBacked());
        ProjectEditorLayout.SETTING.saveStored(props, "a = 1\n");
        assertEquals("a = 1\n", ProjectEditorLayout.SETTING.loadStored(props));
        ProjectEditorLayout.SETTING.saveStored(props, null);
        assertFalse(layoutFile().exists());
    }
}
