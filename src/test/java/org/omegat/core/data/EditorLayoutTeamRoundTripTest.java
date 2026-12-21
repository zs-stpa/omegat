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

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;

import org.eclipse.jgit.api.Git;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import org.omegat.core.team2.RemoteRepositoryProvider;
import org.omegat.core.team2.impl.GITRemoteRepository2;
import org.omegat.gui.editor.ProjectEditorLayout;
import org.omegat.util.OConsts;
import org.omegat.util.TestPreferencesInitializer;

import gen.core.project.RepositoryDefinition;
import gen.core.project.RepositoryMapping;

/**
 * The editor layout stored in a team project reaches the other members,
 * and so does its removal.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class EditorLayoutTeamRoundTripTest {

    private static final String LAYOUT = "# OmegaT editor layout of this project\n"
            + "editor_metadata_gutter = true\n";

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private File remoteDir;
    private ProjectProperties config;
    private RemoteRepositoryProvider provider;

    @BeforeClass
    public static void setUpClass() throws Exception {
        TestPreferencesInitializer.init();
        GITRemoteRepository2.loadPlugins();
    }

    @Before
    public void setUp() throws Exception {
        remoteDir = folder.newFolder("remote");
        Files.writeString(new File(remoteDir, "README").toPath(), "team project\n", StandardCharsets.UTF_8);
        commitRemote("initial team state");
        File projectDir = folder.newFolder("project");
        config = new ProjectProperties(projectDir);
        Files.createDirectories(new File(config.getProjectInternal()).toPath());
        provider = newProvider(projectDir, remoteDir);
    }

    @Test
    public void sharedLayoutReachesTheNextMember() throws Exception {
        ProjectEditorLayout.SETTING.saveStored(config, LAYOUT);
        RealProject.commitProjectSettings(provider, config, ProjectEditorLayout.SETTING);

        ProjectProperties member = syncNewMember("member2");
        assertEquals(LAYOUT, ProjectEditorLayout.SETTING.loadStored(member));
        ProjectEditorLayout.SETTING.apply(member, ProjectEditorLayout.SETTING.loadStored(member));
        assertEquals(LAYOUT, member.getEditorLayout());
    }

    @Test
    public void removedLayoutIsRemovedForTheTeam() throws Exception {
        File remote = new File(remoteDir, OConsts.DEFAULT_INTERNAL + "/" + ProjectEditorLayout.FILE_NAME);
        Files.createDirectories(remote.getParentFile().toPath());
        Files.writeString(remote.toPath(), LAYOUT, StandardCharsets.UTF_8);
        commitRemote("team with a layout");

        RealProject.commitProjectSettings(provider, config, ProjectEditorLayout.SETTING);

        RemoteRepositoryProvider member = newProvider(folder.newFolder("member2"), remoteDir);
        member.switchAllToLatest();
        assertFalse(member.existsInRepositories(
                OConsts.DEFAULT_INTERNAL + "/" + ProjectEditorLayout.FILE_NAME));
    }

    private void commitRemote(String message) throws Exception {
        try (Git git = new File(remoteDir, ".git").exists() ? Git.open(remoteDir)
                : Git.init().setDirectory(remoteDir).call()) {
            git.add().addFilepattern(".").call();
            git.commit().setMessage(message).setAuthor("OmegaT unit test", "test@test.nl").setSign(false)
                    .call();
        }
    }

    private ProjectProperties syncNewMember(String name) throws Exception {
        File memberDir = folder.newFolder(name);
        RemoteRepositoryProvider member = newProvider(memberDir, remoteDir);
        member.switchAllToLatest();
        member.copyFilesFromReposToProject("");
        return new ProjectProperties(memberDir);
    }

    private static RemoteRepositoryProvider newProvider(File projectRoot, File remote) {
        RepositoryDefinition def = new RepositoryDefinition();
        def.setType("git");
        def.setUrl("file://" + remote.getAbsolutePath());
        RepositoryMapping mapping = new RepositoryMapping();
        mapping.setLocal("");
        mapping.setRepository("");
        def.getMapping().add(mapping);
        return new RemoteRepositoryProvider(projectRoot, Collections.singletonList(def),
                new ProjectProperties(projectRoot));
    }
}
