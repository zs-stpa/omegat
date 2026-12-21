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

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Function;

import javax.swing.SwingUtilities;

import org.jspecify.annotations.Nullable;

import org.omegat.core.Core;
import org.omegat.core.CoreEvents;
import org.omegat.core.data.ProjectProperties;
import org.omegat.core.data.TeamSetting;
import org.omegat.core.data.TeamSettingsRegistry;
import org.omegat.core.events.IProjectEventListener;
import org.omegat.util.Log;
import org.omegat.util.OStrings;
import org.omegat.util.Preferences;

/**
 * The editor layout stored in a project
 * ({@code omegat/editor_layout.properties}). While such a project is open,
 * its layout replaces the user's own one; the user's layout is kept aside in
 * the preferences and comes back when the project closes, also after a
 * crash on the next start. In a team project the file is a team setting:
 * changes go to the team with the next synchronisation, and a changed
 * layout from the team replaces the local one on open without a question.
 * A user can ignore a project's layout without removing the file for the
 * others.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public final class ProjectEditorLayout {

    /** Registry key of the team setting. */
    public static final String KEY = "editor_layout";

    /** File name in the project's internal folder. */
    public static final String FILE_NAME = "editor_layout.properties";

    private static final String HEADER = "# OmegaT editor layout of this project\n";

    /** The layout as a team setting, its value is the file content. */
    public static final TeamSetting SETTING = TeamSetting.ofStoredFile(KEY, "TEAM_SETTING_NAME_EDITOR_LAYOUT",
            ProjectProperties::getEditorLayout, ProjectEditorLayout::applySession,
            ProjectEditorLayout::describe, new FileStorage()).withQuietTeamValue();

    /** At most this many ignored projects are remembered. */
    private static final int MAX_IGNORED = 100;

    private static final Object REGISTER_LOCK = new Object();
    private static boolean installed;

    /** Project id of the last asked project, cheap on every drag tick. */
    private static @Nullable ProjectProperties idConfig;
    private static String idValue = "";

    private ProjectEditorLayout() {
    }

    /**
     * Registers the team setting and the project listeners; restores a user
     * layout left aside by a crash. Safe to call more than once.
     */
    static void install() {
        synchronized (REGISTER_LOCK) {
            if (installed) {
                return;
            }
            installed = true;
            if (TeamSettingsRegistry.byKey(KEY) == null) {
                TeamSettingsRegistry.register(SETTING);
            }
        }
        restoreUserLayout();
        CoreEvents.registerProjectChangeListener(event -> {
            if (event == IProjectEventListener.PROJECT_CHANGE_TYPE.LOAD
                    || event == IProjectEventListener.PROJECT_CHANGE_TYPE.CREATE) {
                activate();
                SegmentMetadataConfigDialog.refreshProjectToggle();
            } else if (event == IProjectEventListener.PROJECT_CHANGE_TYPE.CLOSE) {
                restoreUserLayout();
                SegmentMetadataConfigDialog.refreshProjectToggle();
            }
        });
    }

    /** The current layout preferences in the stored file format. */
    static String serializeCurrent() {
        return serializeCurrent(null);
    }

    /**
     * The current layout preferences in the stored file format. Lines of an
     * earlier content whose keys this version does not know are kept, so a
     * file written by a newer OmegaT does not lose them team-wide.
     */
    static String serializeCurrent(@Nullable String earlier) {
        Map<String, String> known = SegmentMetadataConfigDialog.defaultPreferences();
        StringBuilder sb = new StringBuilder(HEADER);
        for (Map.Entry<String, String> entry : known.entrySet()) {
            String value = Preferences.getPreferenceDefault(entry.getKey(), entry.getValue());
            sb.append(entry.getKey()).append(" = ").append(escape(value)).append('\n');
        }
        if (earlier != null) {
            for (String line : earlier.split("\n")) {
                String key = line.split("[=:]", 2)[0].trim();
                if (!line.isBlank() && !line.startsWith("#") && !known.containsKey(key)) {
                    sb.append(line).append('\n');
                }
            }
        }
        return sb.toString();
    }

    /** A value as java.util.Properties reads it back unchanged. */
    private static String escape(String value) {
        String escaped = value.replace("\\", "\\\\");
        return escaped.startsWith(" ") ? "\\" + escaped : escaped;
    }

    /**
     * Sets the layout preferences from stored content. Keys missing from the
     * content get their defaults, so every member sees the same layout from
     * an older file; unknown keys are ignored.
     */
    static void applyToPreferences(String content) {
        Properties properties = new Properties();
        try {
            properties.load(new StringReader(content));
        } catch (IOException ex) {
            Log.logErrorRB(ex, "TEAM_SETTING_APPLY_ERROR");
            return;
        }
        for (Map.Entry<String, String> entry : SegmentMetadataConfigDialog.defaultPreferences()
                .entrySet()) {
            String value = properties.getProperty(entry.getKey(), entry.getValue());
            Preferences.setPreference(entry.getKey(),
                    SegmentMetadataConfigDialog.sanitizeImportedValue(entry.getKey(), value));
        }
    }

    /** Whether the open project carries a layout this user follows. */
    static boolean isActiveForProject() {
        if (!Core.getProject().isProjectLoaded()) {
            return false;
        }
        ProjectProperties config = Core.getProject().getProjectProperties();
        return config.getEditorLayout() != null && !isIgnored(config);
    }

    /**
     * Stores the current layout in the open project and follows it from now
     * on; a team project shares it with the next synchronisation.
     */
    static void storeInProject() throws IOException {
        ProjectProperties config = Core.getProject().getProjectProperties();
        if (config.getEditorLayout() != null && isIgnored(config)) {
            // The project still carries the team's layout: follow it again
            // instead of overwriting it with the user's own one.
            setIgnored(config, false);
            activate();
            return;
        }
        String content = serializeCurrent();
        if (userSnapshot().isEmpty()) {
            // The layout shown now is the user's own one.
            Preferences.setPreference(Preferences.EDITOR_LAYOUT_USER_SNAPSHOT, content);
        }
        config.setEditorLayout(content);
        SETTING.saveStored(config, content);
        Core.getProject().shareProjectSettingOnNextSync(KEY);
    }

    /**
     * Takes layout changes made while the project's layout is followed into
     * the project, so they are kept and shared. Only the session value
     * changes here, cheaply on every slider tick; the next project save
     * writes the file and shares it. No-op otherwise.
     */
    static void updateProject() {
        if (!isActiveForProject()) {
            return;
        }
        ProjectProperties config = Core.getProject().getProjectProperties();
        String content = serializeCurrent(config.getEditorLayout());
        if (content.equals(config.getEditorLayout())) {
            return;
        }
        config.setEditorLayout(content);
        Core.getProject().shareProjectSettingOnNextSync(KEY);
    }

    /**
     * Stops following the project's layout and brings the user's own one
     * back.
     *
     * @param removeFile
     *            true removes the layout file from the project (and from the
     *            team with the next synchronisation), false leaves it for
     *            others and only ignores it for this user
     */
    static void leaveProject(boolean removeFile) throws IOException {
        ProjectProperties config = Core.getProject().getProjectProperties();
        if (removeFile) {
            setIgnored(config, false);
            config.setEditorLayout(null);
            SETTING.saveStored(config, null);
            Core.getProject().shareProjectSettingOnNextSync(KEY);
        } else {
            setIgnored(config, true);
        }
        restoreUserLayout();
    }

    /** Follows the open project's layout, keeping the user's one aside. */
    static void activate() {
        if (!isActiveForProject()) {
            return;
        }
        String content = Core.getProject().getProjectProperties().getEditorLayout();
        if (content == null) {
            return;
        }
        if (userSnapshot().isEmpty()) {
            Preferences.setPreference(Preferences.EDITOR_LAYOUT_USER_SNAPSHOT, serializeCurrent());
        }
        applyToPreferences(content);
        SegmentMetadataConfigDialog.applyPreferencesToEditor();
    }

    /** Brings back the user's own layout kept aside, if any. */
    static void restoreUserLayout() {
        if (userSnapshot().isEmpty()) {
            return;
        }
        applyToPreferences(userSnapshot());
        Preferences.setPreference(Preferences.EDITOR_LAYOUT_USER_SNAPSHOT, "");
        SegmentMetadataConfigDialog.applyPreferencesToEditor();
    }

    /**
     * Session applier of the team setting: a layout from the team (or its
     * removal) takes effect at once when the project is already open.
     */
    private static void applySession(ProjectProperties config, @Nullable String content) {
        config.setEditorLayout(content);
        if (Core.getProject().isProjectLoaded() && Core.getProject().getProjectProperties() == config) {
            SwingUtilities.invokeLater(() -> {
                if (content == null) {
                    restoreUserLayout();
                } else {
                    activate();
                }
            });
        }
    }

    /** The user's own layout kept aside, empty when none is. */
    private static String userSnapshot() {
        return Preferences.getPreferenceDefault(Preferences.EDITOR_LAYOUT_USER_SNAPSHOT, "");
    }

    private static String describe(@Nullable String content) {
        if (content == null) {
            return OStrings.getString("TEAM_SETTING_VALUE_EDITOR_LAYOUT_NONE");
        }
        return OStrings.getString("TEAM_SETTING_VALUE_EDITOR_LAYOUT");
    }

    static boolean isIgnored(ProjectProperties config) {
        return ignoredProjects().contains(projectId(config));
    }

    private static void setIgnored(ProjectProperties config, boolean ignored) {
        Set<String> projects = ignoredProjects();
        boolean changed = ignored ? projects.add(projectId(config)) : projects.remove(projectId(config));
        while (projects.size() > MAX_IGNORED) {
            // the oldest entries go first
            projects.remove(projects.iterator().next());
        }
        if (changed) {
            Preferences.setPreference(Preferences.EDITOR_LAYOUT_IGNORED_PROJECTS,
                    String.join("\n", projects));
        }
    }

    private static Set<String> ignoredProjects() {
        String raw = Preferences.getPreferenceDefault(Preferences.EDITOR_LAYOUT_IGNORED_PROJECTS, "");
        Set<String> projects = new LinkedHashSet<>(Arrays.asList(raw.split("\n")));
        projects.remove("");
        return projects;
    }

    private static String projectId(ProjectProperties config) {
        if (config == idConfig) {
            return idValue;
        }
        File root = new File(config.getProjectRoot());
        String id;
        try {
            id = root.getCanonicalPath();
        } catch (IOException ex) {
            id = root.getAbsolutePath();
        }
        idValue = id;
        idConfig = config;
        return id;
    }

    private static final class FileStorage implements TeamSetting.Storage {

        @Override
        public @Nullable String loadFrom(ProjectProperties config,
                Function<String, @Nullable File> fileResolver) {
            File file = fileResolver.apply(pathsUnderRoot(config).get(0));
            if (file == null || !file.isFile()) {
                return null;
            }
            try {
                return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            } catch (IOException ex) {
                Log.logErrorRB(ex, "TEAM_SETTING_APPLY_ERROR");
                return null;
            }
        }

        @Override
        public void save(ProjectProperties config, @Nullable String raw) throws IOException {
            File file = new File(config.getProjectInternal(), FILE_NAME);
            if (raw == null) {
                Files.deleteIfExists(file.toPath());
            } else {
                Files.createDirectories(file.getParentFile().toPath());
                Files.writeString(file.toPath(), raw, StandardCharsets.UTF_8);
            }
        }

        @Override
        public List<String> pathsUnderRoot(ProjectProperties config) {
            return List.of(config.getProjectInternalRelative() + FILE_NAME);
        }
    }
}
