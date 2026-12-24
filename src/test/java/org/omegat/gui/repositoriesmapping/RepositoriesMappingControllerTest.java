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

package org.omegat.gui.repositoriesmapping;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.List;

import javax.xml.namespace.QName;

import org.junit.Test;

import gen.core.project.RepositoryDefinition;
import gen.core.project.RepositoryMapping;

/**
 * The mapping table must refuse two mappings onto the same local folder:
 * every file under it would match more than one mapping and the project
 * would no longer load ("Multiple mappings for file"). Saving the table
 * keeps the branch and attributes it does not show.
 *
 * @author stephan.pakebusch at zollsoft.de
 */
public class RepositoriesMappingControllerTest {

    private static List<RepositoryDefinition> reposWithLocals(String... locals) {
        RepositoryDefinition repo = new RepositoryDefinition();
        repo.setType("git");
        repo.setUrl("https://example.com/team-project.git");
        for (String local : locals) {
            RepositoryMapping mapping = new RepositoryMapping();
            mapping.setLocal(local);
            mapping.setRepository(local);
            repo.getMapping().add(mapping);
        }
        List<RepositoryDefinition> repos = new ArrayList<>();
        repos.add(repo);
        return repos;
    }

    private static String validate(List<RepositoryDefinition> input) {
        RepositoriesMappingController controller = new RepositoriesMappingController(
                new RepositoriesMappingPanel(), input);
        return controller.validateInput();
    }

    @Test
    public void testBranchIsShownAndKept() {
        List<RepositoryDefinition> input = reposWithLocals("/");
        input.get(0).setBranch("l10n");
        input.get(0).getOtherAttributes().put(new QName("gitUsername"), "translator");
        RepositoriesMappingPanel panel = new RepositoriesMappingPanel();
        RepositoriesMappingController controller = new RepositoriesMappingController(panel, input);
        assertEquals("l10n", panel.tableRepositories.getModel().getValueAt(0, 2));
        RepositoryDefinition saved = controller.getData().get(0);
        assertEquals("l10n", saved.getBranch());
        assertEquals("translator", saved.getOtherAttributes().get(new QName("gitUsername")));
    }

    @Test
    public void testBranchIsDroppedForNonGitRepositories() {
        List<RepositoryDefinition> input = reposWithLocals("/");
        input.get(0).setType("svn");
        input.get(0).setBranch("l10n");
        RepositoriesMappingController controller = new RepositoriesMappingController(
                new RepositoriesMappingPanel(), input);
        assertNull(controller.getData().get(0).getBranch());
    }

    @Test
    public void testUnknownNewBranchIsRejected() {
        RepositoriesMappingPanel panel = new RepositoriesMappingPanel();
        RepositoriesMappingController controller = new RepositoriesMappingController(panel, reposWithLocals("/"));
        controller.branchChecker = (url, branch) -> false;
        panel.tableRepositories.getModel().setValueAt("gone", 0, 2);
        assertNotNull("a branch the remote does not have must be rejected", controller.onOk());
        assertNull(controller.getResult());
    }

    @Test
    public void testUnreachableRemoteOnlyWarns() {
        RepositoriesMappingPanel panel = new RepositoriesMappingPanel();
        RepositoriesMappingController controller = new RepositoriesMappingController(panel, reposWithLocals("/"));
        controller.branchChecker = (url, branch) -> null;
        panel.tableRepositories.getModel().setValueAt("l10n", 0, 2);
        assertNull(controller.onOk());
        assertNotNull(controller.getUncheckedBranchWarning());
        assertEquals("l10n", controller.getResult().get(0).getBranch());
    }

    @Test
    public void testChangedUrlWithSameBranchIsAsked() {
        List<RepositoryDefinition> input = reposWithLocals("/");
        input.get(0).setBranch("l10n");
        RepositoriesMappingPanel panel = new RepositoriesMappingPanel();
        RepositoriesMappingController controller = new RepositoriesMappingController(panel, input);
        panel.tableRepositories.getModel().setValueAt("https://example.com/moved.git", 0, 1);
        List<RepositoriesMappingController.BranchCheck> checks = controller.pendingBranchChecks();
        assertEquals(1, checks.size());
        assertEquals("https://example.com/moved.git", checks.get(0).url);
    }

    @Test
    public void testNonGitAndClearedBranchesAreNotAsked() {
        List<RepositoryDefinition> input = reposWithLocals("/");
        input.get(0).setType("svn");
        RepositoriesMappingPanel panel = new RepositoriesMappingPanel();
        RepositoriesMappingController controller = new RepositoriesMappingController(panel, input);
        panel.tableRepositories.getModel().setValueAt("l10n", 0, 2);
        assertEquals(0, controller.pendingBranchChecks().size());
        List<RepositoryDefinition> git = reposWithLocals("/");
        git.get(0).setBranch("l10n");
        RepositoriesMappingPanel gitPanel = new RepositoriesMappingPanel();
        RepositoriesMappingController gitController = new RepositoriesMappingController(gitPanel, git);
        gitPanel.tableRepositories.getModel().setValueAt("  ", 0, 2);
        assertEquals(0, gitController.pendingBranchChecks().size());
        assertNull("a cleared branch removes the setting", gitController.getData().get(0).getBranch());
    }

    @Test
    public void testUnchangedBranchIsNotAsked() {
        List<RepositoryDefinition> input = reposWithLocals("/");
        input.get(0).setBranch("l10n");
        RepositoriesMappingController controller = new RepositoriesMappingController(
                new RepositoriesMappingPanel(), input);
        controller.branchChecker = (url, branch) -> {
            throw new AssertionError("unchanged branch must not be checked");
        };
        assertNull(controller.onOk());
    }

    @Test
    public void testDistinctLocalFoldersAreValid() {
        assertNull(validate(reposWithLocals("/", "/glossary")));
    }

    @Test
    public void testDuplicateLocalFolderIsRejected() {
        assertNotNull("duplicate local folders must be rejected",
                validate(reposWithLocals("/", "/")));
    }

    @Test
    public void testSlashVariantsOfSameFolderAreRejected() {
        assertNotNull("the empty local path and the root slash address the same folder",
                validate(reposWithLocals("", "/")));
    }
}
