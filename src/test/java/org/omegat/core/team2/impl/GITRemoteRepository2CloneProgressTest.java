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

package org.omegat.core.team2.impl;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.apache.commons.io.FileUtils;
import org.eclipse.jgit.api.Git;
import org.junit.After;
import org.junit.Test;

import org.omegat.core.TestCoreInitializer;
import org.omegat.core.team2.ProjectTeamSettings;
import org.omegat.gui.main.IMainWindow;

import gen.core.project.RepositoryDefinition;

/**
 * Cloning a team repository reports progress in the status bar.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public class GITRemoteRepository2CloneProgressTest {

    private final List<String> keys = Collections.synchronizedList(new ArrayList<>());
    private final List<File> temp = new ArrayList<>();

    @After
    public void tearDown() throws Exception {
        TestCoreInitializer.initMainWindow(null);
        for (File f : temp) {
            FileUtils.deleteQuietly(f);
        }
    }

    @Test
    public void cloneShowsProgressMessages() throws Exception {
        // A GUI main window: progress is throttled, not reduced to tasks.
        TestCoreInitializer.initMainWindow((IMainWindow) Proxy.newProxyInstance(
                IMainWindow.class.getClassLoader(), new Class<?>[] { IMainWindow.class },
                (proxy, method, args) -> {
                    if (method.getName().equals("showStatusMessageRB")) {
                        keys.add((String) args[0]);
                    }
                    return null;
                }));
        File remote = tempDir("omegat-clone-remote");
        try (Git git = Git.init().setDirectory(remote).call()) {
            for (int i = 0; i < 20; i++) {
                Files.writeString(new File(remote, "file" + i + ".txt").toPath(), "content " + i);
            }
            git.add().addFilepattern(".").call();
            git.commit().setMessage("init").setAuthor("OmegaT unit test", "test@test.nl").setSign(false).call();
        }
        RepositoryDefinition def = new RepositoryDefinition();
        def.setType("GIT");
        def.setUrl(remote.toURI().toString());
        File base = tempDir("omegat-clone-local");

        new GITRemoteRepository2().init(def, new File(base, "clone"), new ProjectTeamSettings(base));

        assertTrue("clone progress expected in the status bar, got " + keys,
                keys.contains(CloneProgressMonitor.MESSAGE_KEY)
                        || keys.contains(CloneProgressMonitor.MESSAGE_KEY_UNKNOWN_TOTAL));
        assertEquals("the done note replaces the progress at the end", CloneProgressMonitor.MESSAGE_KEY_DONE,
                keys.get(keys.size() - 1));
    }

    private File tempDir(String prefix) throws Exception {
        File dir = Files.createTempDirectory(prefix).toFile();
        temp.add(dir);
        return dir;
    }
}
