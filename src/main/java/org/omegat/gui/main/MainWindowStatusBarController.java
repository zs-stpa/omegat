/**************************************************************************
 OmegaT - Computer Assisted Translation (CAT) tool
          with fuzzy matching, translation memory, keyword search,
          glossaries, and translation leveraging into updated projects.

 Copyright (C) 2000-2006 Keith Godfrey, Maxym Mykhalchuk, Henry Pijffers,
               2000-2006 Benjamin Siband, and Kim Bruning
               2007 Zoltan Bartko
               2008 Andrzej Sawula, Alex Buloichik
               2014 Piotr Kulik
               2015 Aaron Madlon-Kay
               2023 Jean-Christophe Helary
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

package org.omegat.gui.main;

import org.omegat.core.Core;
import org.omegat.core.CoreEvents;
import org.omegat.core.events.IProjectEventListener;
import org.omegat.gui.editor.EditorController;
import org.omegat.gui.editor.EsperantoXInput;
import org.omegat.gui.editor.EsperantoXKeyDispatcher;
import org.omegat.util.OStrings;
import org.omegat.util.Preferences;
import org.omegat.util.StringUtil;
import org.omegat.util.gui.UIThreadsUtil;
import org.openide.awt.Mnemonics;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.Timer;
import javax.swing.border.Border;
import java.awt.Color;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;

public final class MainWindowStatusBarController {
    private static final Border ACTIVE_BORDER = BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(0x39, 0xFF, 0x14), 2, true),
            BorderFactory.createEmptyBorder(0, 3, 0, 3));

    private final MainWindowStatusBar mainWindowStatusBar;

    public MainWindowStatusBarController() {
        mainWindowStatusBar = new MainWindowStatusBar();
        updateProgressText(getProgressMode());
        mainWindowStatusBar.progressLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                MainWindowStatusBar.StatusBarMode[] modes = MainWindowStatusBar.StatusBarMode.values();
                MainWindowStatusBar.StatusBarMode progressMode = modes[(getProgressMode().ordinal() + 1)
                        % modes.length];
                Preferences.setPreference(Preferences.SB_PROGRESS_MODE, progressMode);
                updateProgressText(progressMode);
            }
        });
        mainWindowStatusBar.esperantoLabel.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getButton() != MouseEvent.BUTTON1) {
                    return;
                }
                // The switch stays where the user clicked it until the next
                // project event, even when the new mode would hide it.
                esperantoShownByClick = true;
                EsperantoXInput.setMode(EsperantoXInput.next(EsperantoXInput.getMode()));
            }
        });
        updateEsperantoLabel();
        // The x method works in every text field, not only in the editor.
        EsperantoXKeyDispatcher.install();
        EsperantoXInput.addModeListener(() -> UIThreadsUtil.executeInSwingThread(this::updateEsperantoLabel));
        CoreEvents.registerProjectChangeListener(eventType -> {
            if (eventType.equals(IProjectEventListener.PROJECT_CHANGE_TYPE.CLOSE)) {
                updateProgressText(getProgressMode());
                resetLengthLabel();
            }
            esperantoShownByClick = false;
            updateEsperantoLabel();
        });
    }

    private boolean esperantoShownByClick;

    /**
     * Show whether the Esperanto x method is active and in which mode. The
     * label is framed green while active, dimmed while it does not apply,
     * and hidden where it does not matter (see
     * {@link EsperantoXInput#isSwitchShown()}).
     */
    void updateEsperantoLabel() {
        EsperantoXInput.Mode mode = EsperantoXInput.getMode();
        boolean active = EsperantoXInput.isActive();
        JLabel label = mainWindowStatusBar.esperantoLabel;
        label.setText(OStrings.getString("MW_EO_X_INPUT_LABEL"));
        // hidden by default where no Esperanto is involved
        // a click keeps it visible, but hiding it on purpose always wins
        label.setVisible(mode != EsperantoXInput.Mode.HIDDEN
                && (EsperantoXInput.isSwitchShown() || esperantoShownByClick));
        label.setEnabled(active);
        // A neon green frame marks the active method at a glance.
        label.setBorder(active ? ACTIVE_BORDER : mainWindowStatusBar.esperantoBorder);
        label.setToolTipText(OStrings.getString("MW_EO_X_INPUT_TOOLTIP_" + mode.name()));
        // Screen readers get the state in words, not only the green frame.
        label.getAccessibleContext().setAccessibleName(OStrings.getString(
                active ? "MW_EO_X_INPUT_A11Y_ACTIVE" : "MW_EO_X_INPUT_A11Y_INACTIVE",
                Mnemonics.removeMnemonics(OStrings.getString("MW_OPTIONSMENU_EO_X_INPUT_" + mode.name()))));
        label.getAccessibleContext().setAccessibleDescription(label.getToolTipText());
    }

    private void resetLengthLabel() {
        Mnemonics.setLocalizedText(mainWindowStatusBar.lengthLabel,
                OStrings.getString("MW_SEGMENT_LENGTH_DEFAULT"));
    }

    private MainWindowStatusBar.StatusBarMode getProgressMode() {
        return Preferences.getPreferenceEnumDefault(Preferences.SB_PROGRESS_MODE,
                MainWindowStatusBar.StatusBarMode.DEFAULT);
    }

    private void updateProgressText(MainWindowStatusBar.StatusBarMode progressMode) {
        String statusText;
        String tooltipText;
        if (progressMode == MainWindowStatusBar.StatusBarMode.PERCENTAGE) {
            statusText = OStrings.getProgressBarDefaultPrecentageText();
            tooltipText = OStrings.getString("MW_PROGRESS_TOOLTIP_PERCENTAGE");
        } else {
            statusText = OStrings.getString("MW_PROGRESS_DEFAULT");
            tooltipText = OStrings.getString("MW_PROGRESS_TOOLTIP");
        }
        if (Core.getProject().isProjectLoaded()) {
            ((EditorController) Core.getEditor()).showStat();
        } else {
            Mnemonics.setLocalizedText(mainWindowStatusBar.progressLabel, statusText);
        }
        mainWindowStatusBar.setToolTipText(tooltipText);
    }

    public MainWindowStatusBar getUI() {
        return mainWindowStatusBar;
    }

    public void showStatusMessageRB(final String messageKey, final Object... params) {
        final String msg = getLocalizedString(messageKey, params);
        UIThreadsUtil.executeInSwingThread(() -> mainWindowStatusBar.setStatusLabel(msg));
    }

    private String getLocalizedString(String messageKey, Object... params) {
        if (messageKey == null || messageKey.isEmpty()) {
            return " ";
        } else if (params == null) {
            return OStrings.getString(messageKey);
        } else {
            return StringUtil.format(OStrings.getString(messageKey), params);
        }
    }

    public void showTimedStatusMessageRB(String messageKey, Object... params) {
        showStatusMessageRB(messageKey, params);

        if (messageKey == null || messageKey.isEmpty()) {
            return;
        }

        // clear the message after 10 seconds
        String localizedString = getLocalizedString(messageKey, params);
        Timer timer = new Timer(10_000, evt -> {
            String text = mainWindowStatusBar.getStatusLabel();
            if (localizedString.equals(text)) {
                mainWindowStatusBar.setStatusLabel(null);
            }
        });
        timer.setRepeats(false); // one-time only
        timer.start();
    }

    /**
     * Show message in progress bar.
     *
     * @param messageText
     *            message text
     */
    public void showProgressMessage(String messageText) {
        mainWindowStatusBar.setProgressLabel(messageText);
    }

    /**
     * Show message in length label.
     *
     * @param messageText
     *            message text
     */
    public void showLengthMessage(String messageText) {
        mainWindowStatusBar.setLengthLabel(messageText);
    }

    public void showLockInsertMessage(String messageText, String toolTip) {
        mainWindowStatusBar.setLockInsertLabel(messageText);
        mainWindowStatusBar.setLockInsertToolTipText(toolTip);
    }

    public void showStatusMessage(String message) {
        mainWindowStatusBar.setStatusLabel(message);
    }
}
