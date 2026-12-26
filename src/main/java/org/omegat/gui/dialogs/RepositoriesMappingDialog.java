/**************************************************************************
 OmegaT - Computer Assisted Translation (CAT) tool
          with fuzzy matching, translation memory, keyword search,
          glossaries, and translation leveraging into updated projects.

 Copyright (C) 2014 Alex Buloichik
               2025 Hiroshi Miura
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

package org.omegat.gui.dialogs;

import gen.core.project.RepositoryDefinition;
import org.jspecify.annotations.Nullable;
import org.omegat.gui.repositoriesmapping.RepositoriesMappingController;
import org.omegat.gui.repositoriesmapping.RepositoriesMappingPanel;
import org.omegat.util.OStrings;
import org.omegat.util.gui.StaticUIUtils;
import org.openide.awt.Mnemonics;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Frame;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.concurrent.ExecutionException;

/**
 * Dialog for repository mapping.
 *
 * @author Hiroshi Miura
 */
@SuppressWarnings("serial")
public class RepositoriesMappingDialog extends JDialog {
    JButton cancelButton;
    JButton okButton;
    JLabel statusLabel;
    // set when the dialog is left while a branch check is still running
    private boolean cancelled;

    @Nullable List<RepositoryDefinition> result;

    /**
     * Creates new form RepositoriesMappingDialog
     */
    public RepositoriesMappingDialog(Frame parent, boolean modal) {
        super(parent, modal);
        initComponents();
        setLocationRelativeTo(parent);
    }

    /**
     * Show the dialog and return the resulting repositories definitions, or null if cancelled.
     */
    public @Nullable List<RepositoryDefinition> show(List<RepositoryDefinition> input) {
        result = null;
        init(input);
        setVisible(true);
        dispose();
        return result;
    }

    /**
     * Bind panel and controller and register the button actions. The result
     * is captured on a successful OK only, so every other way of leaving the
     * dialog (Cancel, Escape, window close) discards the table state instead
     * of applying it.
     */
    void init(List<RepositoryDefinition> input) {
        RepositoriesMappingPanel panel = new RepositoriesMappingPanel();
        add(panel, BorderLayout.CENTER);
        // Core controller binds logic to the panel
        RepositoriesMappingController controller = new RepositoriesMappingController(panel, input);
        panel.getRootPane().setDefaultButton(okButton);
        StaticUIUtils.setEscapeClosable(this);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                cancelled = true;
            }
        });

        okButton.addActionListener(e -> {
            String err = controller.prepareOk();
            if (err != null) {
                showError(panel, err);
                return;
            }
            List<RepositoriesMappingController.BranchCheck> checks = controller.pendingBranchChecks();
            if (checks.isEmpty()) {
                finish(panel, controller);
                return;
            }
            // asking the remote takes up to the network timeout: keep the
            // dialog responsive, lock what the check depends on, say why
            setChecking(controller, true);
            new SwingWorker<@Nullable String, Void>() {
                @Override
                protected @Nullable String doInBackground() {
                    return controller.checkBranches(checks);
                }

                @Override
                protected void done() {
                    setChecking(controller, false);
                    if (cancelled) {
                        return;
                    }
                    String branchErr;
                    try {
                        branchErr = get();
                    } catch (InterruptedException | ExecutionException ex) {
                        branchErr = ex.getMessage();
                    }
                    if (branchErr != null) {
                        showError(panel, branchErr);
                        controller.focusFailedBranch();
                        return;
                    }
                    finish(panel, controller);
                }
            }.execute();
        });
        cancelButton.addActionListener(e -> {
            cancelled = true;
            controller.onCancel();
            setVisible(false);
        });
    }

    private void setChecking(RepositoriesMappingController controller, boolean checking) {
        String status = checking ? OStrings.getString("RMD_CHECKING_BRANCHES") : null;
        if (checking) {
            // the focused OK is about to be disabled
            cancelButton.requestFocusInWindow();
        }
        okButton.setEnabled(!checking);
        controller.setEditable(!checking);
        statusLabel.setText(checking ? status : " ");
        // read out with the focused button, a plain label change is not
        okButton.getAccessibleContext().setAccessibleDescription(status);
        cancelButton.getAccessibleContext().setAccessibleDescription(status);
    }

    private void finish(RepositoriesMappingPanel panel, RepositoriesMappingController controller) {
        controller.finishOk();
        result = controller.getResult();
        if (controller.getUncheckedBranchWarning() != null) {
            JOptionPane.showMessageDialog(panel, controller.getUncheckedBranchWarning(),
                    OStrings.getString("TF_WARNING"), JOptionPane.WARNING_MESSAGE);
        }
        setVisible(false);
    }

    private static void showError(RepositoriesMappingPanel panel, String err) {
        JOptionPane.showMessageDialog(panel, err, OStrings.getString("TF_ERROR"), JOptionPane.ERROR_MESSAGE);
    }

    private void initComponents() {
        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setTitle(OStrings.getString("RMD_TITLE")); // NOI18N
        setMinimumSize(new Dimension(600, 400));
        setPreferredSize(new Dimension(900, 500));

        JPanel buttonPanel = new JPanel();
        okButton = new JButton();
        cancelButton = new JButton();
        buttonPanel.setBorder(BorderFactory.createEmptyBorder(0, 10, 10, 10));
        buttonPanel.setLayout(new BoxLayout(buttonPanel, BoxLayout.LINE_AXIS));
        statusLabel = new JLabel(" ");
        buttonPanel.add(statusLabel);
        buttonPanel.add(Box.createHorizontalGlue());
        Mnemonics.setLocalizedText(okButton, OStrings.getString("BUTTON_OK"));
        buttonPanel.add(okButton);
        Mnemonics.setLocalizedText(cancelButton, OStrings.getString("BUTTON_CANCEL"));
        buttonPanel.add(cancelButton);

        add(buttonPanel, BorderLayout.SOUTH);
    }
}
