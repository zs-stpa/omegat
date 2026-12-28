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

import org.jspecify.annotations.Nullable;

import org.omegat.core.Core;
import org.omegat.core.data.ProjectProperties;
import org.omegat.util.Preferences;

/**
 * Esperanto input with the x method: typing x after c, g, h, j, s or u turns
 * the letter into ĉ, ĝ, ĥ, ĵ, ŝ or ŭ, like a dead key. Typing x once more
 * right after such a conversion restores the plain letter and the x, so "cxx"
 * gives "cx".
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
public final class EsperantoXInput {

    /** When the x method is active. */
    public enum Mode {
        /** Active when the project's source or target language is Esperanto. */
        AUTO,
        /** Always active. */
        ON,
        /** Never active. */
        OFF,
        /** Never active, and no switch in the status bar. */
        HIDDEN
    }

    private static final String PLAIN = "cghjsuCGHJSU";
    private static final String ACCENTED = "ĉĝĥĵŝŭĈĜĤĴŜŬ";

    private EsperantoXInput() {
    }

    /**
     * @return the configured mode, {@link Mode#AUTO} by default
     */
    public static Mode getMode() {
        return Preferences.getPreferenceEnumDefault(Preferences.EO_X_INPUT_MODE, Mode.AUTO);
    }

    /**
     * Store the mode.
     *
     * @param mode
     *            new mode
     */
    public static void setMode(Mode mode) {
        Preferences.setPreference(Preferences.EO_X_INPUT_MODE, mode);
    }

    /**
     * Registers a listener called after each change of the mode preference,
     * however it was changed, so the status bar and the menu always show the
     * same mode.
     */
    public static void addModeListener(Runnable listener) {
        Preferences.addPropertyChangeListener(Preferences.EO_X_INPUT_MODE, e -> listener.run());
    }

    /**
     * @return the mode that follows the given one when the status bar label
     *         is clicked
     */
    public static Mode next(Mode mode) {
        // Hidden is chosen in the menu; a click cycles the visible modes.
        switch (mode) {
        case AUTO:
            return Mode.ON;
        case ON:
            return Mode.OFF;
        default:
            return Mode.AUTO;
        }
    }

    /**
     * @return whether the x method applies to the open project
     */
    public static boolean isActive() {
        Mode mode = getMode();
        if (mode != Mode.AUTO) {
            return mode == Mode.ON;
        }
        if (!Core.getProject().isProjectLoaded()) {
            return false;
        }
        return isEsperantoProject(Core.getProject().getProjectProperties());
    }

    /**
     * @return whether the status bar shows the method's switch: only where it
     *         matters, i.e. in a project with Esperanto as source or target
     *         language (also when off, but never when hidden) and whenever
     *         the method is always on, as it then changes typing everywhere;
     *         the menu stays available in any case
     */
    public static boolean isSwitchShown() {
        Mode mode = getMode();
        if (mode == Mode.ON) {
            return true;
        }
        if (mode == Mode.HIDDEN) {
            return false;
        }
        return Core.getProject().isProjectLoaded()
                && isEsperantoProject(Core.getProject().getProjectProperties());
    }

    /**
     * @return whether source or target language of the project is Esperanto
     */
    static boolean isEsperantoProject(@Nullable ProjectProperties props) {
        if (props == null) {
            return false;
        }
        return isEsperanto(props.getSourceLanguage().getLanguageCode())
                || isEsperanto(props.getTargetLanguage().getLanguageCode());
    }

    private static boolean isEsperanto(String code) {
        return "eo".equalsIgnoreCase(code) || "epo".equalsIgnoreCase(code);
    }

    /**
     * @return whether the character is an x that may trigger a conversion
     */
    public static boolean isTrigger(char typed) {
        return typed == 'x' || typed == 'X';
    }

    /**
     * Convert a letter typed before x.
     *
     * @param previous
     *            the character before the caret
     * @return the accented letter, or {@code null} if the character has none
     */
    public static @Nullable String accent(char previous) {
        int i = PLAIN.indexOf(previous);
        return i < 0 ? null : String.valueOf(ACCENTED.charAt(i));
    }

    /**
     * Undo a conversion when x is typed once more.
     *
     * @param previous
     *            the accented character before the caret
     * @param typed
     *            the x that was typed, keeping its case
     * @return the plain letter followed by the typed x, or {@code null} if
     *         the character is not an accented Esperanto letter
     */
    public static @Nullable String restore(char previous, char typed) {
        int i = ACCENTED.indexOf(previous);
        return i < 0 ? null : PLAIN.charAt(i) + String.valueOf(typed);
    }
}
