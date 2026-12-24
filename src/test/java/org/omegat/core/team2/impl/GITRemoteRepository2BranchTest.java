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
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import java.util.ArrayList;
import java.util.List;

import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.lib.StoredConfig;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import gen.core.project.RepositoryDefinition;
import org.omegat.core.team2.IRemoteRepository2;
import org.omegat.core.team2.ProjectTeamSettings;

/**
 * The branch attribute of a git repository definition selects the branch
 * that is checked out, committed to and pushed; without it the remote's
 * default branch is used. A missing branch never makes the copy switch
 * branches: it stays where it is, or goes offline.
 *
 * @author stephan.pakebusch at zollsoft.de
 */
public class GITRemoteRepository2BranchTest {

    private static final String FILE = "a.txt";
    private static final String BRANCH = "l10n";

    @Rule
    public final TemporaryFolder temp = new TemporaryFolder();

    private Path remoteDir;
    private Path workDir;
    private final List<GITRemoteRepository2> opened = new ArrayList<>();

    @Before
    public void setUp() throws Exception {
        remoteDir = temp.newFolder("remote").toPath();
        workDir = temp.newFolder("work").toPath();
        try (Git git = Git.init().setDirectory(remoteDir.toFile()).setInitialBranch("master").call()) {
            commit(git, "on master");
            git.checkout().setCreateBranch(true).setName(BRANCH).call();
            commit(git, "on " + BRANCH);
            git.checkout().setName("master").call();
        }
    }

    @After
    public void tearDown() {
        opened.forEach(rr -> rr.repository.close());
    }

    @Test
    public void testDefaultBranchWithoutAttribute() throws Exception {
        GITRemoteRepository2 rr = open(null);
        assertEquals("on master", content());
        assertEquals("master", rr.repository.getBranch());
    }

    @Test
    public void testBlankAttributeMeansDefaultBranch() throws Exception {
        open("  ");
        assertEquals("on master", content());
    }

    @Test
    public void testBranchAttributeIsCheckedOut() throws Exception {
        GITRemoteRepository2 rr = open(BRANCH);
        assertEquals("on " + BRANCH, content());
        assertEquals(BRANCH, rr.repository.getBranch());
    }

    @Test
    public void testBranchAttributeOnExistingClone() throws Exception {
        open(null);
        GITRemoteRepository2 rr = open(BRANCH);
        assertEquals("on " + BRANCH, content());
        assertEquals(BRANCH, rr.repository.getBranch());
    }

    @Test(expected = IRemoteRepository2.BranchMissingException.class)
    public void testMissingBranchOnFreshCloneGoesOffline() throws Exception {
        // the clone's default branch is nobody's choice: do not push there
        open("no-such-branch");
    }

    @Test
    public void testRemovedAttributeGoesBackToTheDefaultBranch() throws Exception {
        open(BRANCH);
        GITRemoteRepository2 rr = open(null);
        assertEquals("master", rr.repository.getBranch());
        assertEquals("on master", content());
    }

    @Test
    public void testSyncOrderAfterMistypedBranchStaysOnTheBranch() throws Exception {
        open(BRANCH);
        GITRemoteRepository2 rr = open(BRANCH + "x");
        String base = rr.getCurrentVersion();
        // as RebaseAndCommit does: base version, then latest, then commit
        rr.switchToVersion(base);
        rr.switchToVersion(null);
        assertEquals(BRANCH, rr.repository.getBranch());
        Files.writeString(cloneDir().toPath().resolve(FILE), "synced", StandardCharsets.UTF_8);
        rr.addForCommit(FILE);
        rr.commit(null, "sync after a mistyped branch");
        try (Git git = Git.open(remoteDir.toFile())) {
            assertEquals("on master", Files.readString(remoteDir.resolve(FILE), StandardCharsets.UTF_8));
            git.checkout().setName(BRANCH).call();
            assertEquals("synced", Files.readString(remoteDir.resolve(FILE), StandardCharsets.UTF_8));
            git.checkout().setName("master").call();
        }
    }

    @Test
    public void testMistypedBranchKeepsTheCopysBranch() throws Exception {
        open(BRANCH);
        GITRemoteRepository2 rr = open(BRANCH + "x");
        assertEquals("no switch, so nothing is merged across branches", "on " + BRANCH, content());
        assertEquals(BRANCH, rr.repository.getBranch());
        Files.writeString(cloneDir().toPath().resolve(FILE), "changed", StandardCharsets.UTF_8);
        rr.addForCommit(FILE);
        rr.commit(null, "change after a mistyped branch");
        try (Git git = Git.open(remoteDir.toFile())) {
            assertEquals("master must stay untouched", "on master",
                    Files.readString(remoteDir.resolve(FILE), StandardCharsets.UTF_8));
            git.checkout().setName(BRANCH).call();
            assertEquals("changed", Files.readString(remoteDir.resolve(FILE), StandardCharsets.UTF_8));
            git.checkout().setName("master").call();
        }
    }

    @Test
    public void testBranchDeletedOnRemoteGoesOffline() throws Exception {
        GITRemoteRepository2 rr = open(BRANCH);
        try (Git git = Git.open(remoteDir.toFile())) {
            git.branchDelete().setForce(true).setBranchNames(BRANCH).call();
        }
        try {
            rr.switchToVersion(null);
            fail("a branch deleted under this copy must not fall back to another branch");
        } catch (IRemoteRepository2.BranchMissingException expected) {
            // offline: the copy is left as it is
        }
        assertEquals("on " + BRANCH, content());
        assertEquals(BRANCH, rr.repository.getBranch());
    }

    @Test
    public void testCredentialsAreMasked() {
        assertEquals("https://example.org/team.git",
                GITRemoteRepository2.maskCredentials("https://user:secret@example.org/team.git"));
        assertEquals("ssh://example.org/team.git",
                GITRemoteRepository2.maskCredentials("ssh://git@example.org/team.git"));
        assertEquals("file:///tmp/team.git", GITRemoteRepository2.maskCredentials("file:///tmp/team.git"));
    }

    @Test
    public void testRemoteBranchExists() {
        String url = remoteDir.toUri().toString();
        assertEquals(Boolean.TRUE, GITRemoteRepository2.remoteBranchExists(url, BRANCH));
        assertEquals(Boolean.FALSE, GITRemoteRepository2.remoteBranchExists(url, "no-such-branch"));
        assertNull("an unreachable remote gives no answer", GITRemoteRepository2
                .remoteBranchExists(temp.getRoot().toPath().resolve("missing").toUri().toString(), BRANCH));
    }

    @Test
    public void testCommitGoesToTheBranch() throws Exception {
        GITRemoteRepository2 rr = open(BRANCH);
        Files.writeString(cloneDir().toPath().resolve(FILE), "changed", StandardCharsets.UTF_8);
        rr.addForCommit(FILE);
        rr.commit(null, "change on " + BRANCH);
        try (Git git = Git.open(remoteDir.toFile())) {
            git.checkout().setName(BRANCH).call();
            assertEquals("changed", Files.readString(remoteDir.resolve(FILE), StandardCharsets.UTF_8));
            git.checkout().setName("master").call();
            assertEquals("on master", Files.readString(remoteDir.resolve(FILE), StandardCharsets.UTF_8));
        }
    }

    private GITRemoteRepository2 open(String branch) throws Exception {
        RepositoryDefinition def = new RepositoryDefinition();
        def.setType("git");
        def.setUrl(remoteDir.toUri().toString());
        def.setBranch(branch);
        GITRemoteRepository2 rr = new GITRemoteRepository2();
        rr.init(def, cloneDir(), new ProjectTeamSettings(workDir.toFile()));
        opened.add(rr);
        // independent of the user's git configuration
        StoredConfig config = rr.repository.getConfig();
        config.setBoolean("commit", null, "gpgsign", false);
        config.save();
        rr.switchToVersion(null);
        return rr;
    }

    private File cloneDir() {
        return workDir.resolve("clone").toFile();
    }

    private String content() throws IOException {
        return Files.readString(cloneDir().toPath().resolve(FILE), StandardCharsets.UTF_8);
    }

    private static void commit(Git git, String text) throws Exception {
        Files.writeString(git.getRepository().getWorkTree().toPath().resolve(FILE), text, StandardCharsets.UTF_8);
        git.add().addFilepattern(FILE).call();
        git.commit().setMessage(text).setAuthor("OmegaT unit test", "test@example.org").setSign(false).call();
    }
}
