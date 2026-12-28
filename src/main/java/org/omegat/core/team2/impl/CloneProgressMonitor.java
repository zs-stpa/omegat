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

import java.net.URISyntaxException;
import java.util.function.BiConsumer;
import java.util.function.LongSupplier;
import java.util.regex.Pattern;

import org.eclipse.jgit.lib.ProgressMonitor;
import org.eclipse.jgit.transport.URIish;

import org.omegat.core.Core;
import org.omegat.gui.main.ConsoleWindow;
import org.omegat.gui.main.IMainWindow;

/**
 * Reports the progress of a git clone in the status bar, so that a long
 * download of a team repository does not look like a hang. JGit calls
 * {@link #update(int)} very often; the status bar is refreshed at most every
 * {@value #INTERVAL_MS} ms and whenever a new task starts; in console mode,
 * where every message becomes a line of output, only task starts and ends
 * are shown. User name and password in the URL are never shown. JGit calls
 * the monitor from the cloning thread only, so the fields need no locking.
 *
 * @author Stephan Pakebusch
 * @author stephan.pakebusch at zollsoft.de
 */
final class CloneProgressMonitor implements ProgressMonitor {

    static final String MESSAGE_KEY = "TEAM_CLONE_PROGRESS";
    static final String MESSAGE_KEY_UNKNOWN_TOTAL = "TEAM_CLONE_PROGRESS_COUNT";
    static final String MESSAGE_KEY_DONE = "TEAM_CLONE_DONE";
    static final long INTERVAL_MS = 250;

    /**
     * Scheme followed by user info: a user:password pair up to the last @,
     * since a password may hold an unencoded slash or @, otherwise a user
     * name up to the last @ before the path.
     */
    private static final Pattern CREDENTIALS = Pattern
            .compile("(?i)^([a-z][a-z0-9+.-]*://)(?:[^/@:]*:.*|[^/?#]*)@");

    private final String url;
    private final BiConsumer<String, Object[]> sink;
    private final LongSupplier clock;
    private final boolean tasksOnly;

    private String task = "";
    private int total;
    private int done;
    private boolean shown;
    private long lastShown;

    /**
     * Monitor that writes to the main window's status bar.
     *
     * @param url
     *            repository being cloned, shown in the message
     */
    CloneProgressMonitor(String url) {
        this(url, CloneProgressMonitor::showInStatusBar, System::currentTimeMillis,
                Core.getMainWindow() instanceof ConsoleWindow);
    }

    CloneProgressMonitor(String url, BiConsumer<String, Object[]> sink, LongSupplier clock,
            boolean tasksOnly) {
        this.url = withoutCredentials(url);
        this.sink = sink;
        this.clock = clock;
        this.tasksOnly = tasksOnly;
    }

    /**
     * The URL without user name and password, e.g. an access token written
     * into the URL as https://user:token@host/repo.git.
     */
    static String withoutCredentials(String url) {
        // Checked for every URL: URIish misses an upper-case scheme or an
        // unencoded slash in the password and returns them unchanged.
        String stripped = CREDENTIALS.matcher(url).replaceFirst("$1");
        try {
            URIish uri = new URIish(stripped);
            if (uri.getUser() == null && uri.getPass() == null) {
                return stripped;
            }
            return uri.setUser(null).setPass(null).toString();
        } catch (URISyntaxException ex) {
            return stripped;
        }
    }

    /**
     * Replace the progress with a note that the download is complete while
     * the project is being prepared.
     */
    void finish() {
        if (!tasksOnly) {
            sink.accept(MESSAGE_KEY_DONE, new Object[0]);
        }
    }

    /** Remove the progress message, e.g. after a failed clone. */
    void clear() {
        if (!tasksOnly) {
            sink.accept("", new Object[0]);
        }
    }

    private static void showInStatusBar(String key, Object[] params) {
        IMainWindow window = Core.getMainWindow();
        if (window != null) {
            window.showStatusMessageRB(key, params);
        }
    }

    @Override
    public void start(int totalTasks) {
    }

    @Override
    public void beginTask(String title, int totalWork) {
        task = title;
        total = totalWork;
        done = 0;
        show(true);
    }

    @Override
    public void update(int completed) {
        done += completed;
        show(false);
    }

    @Override
    public void endTask() {
        if (total > 0) {
            done = total;
        }
        show(true);
    }

    @Override
    public boolean isCancelled() {
        return false;
    }

    @Override
    public void showDuration(boolean enabled) {
    }

    private void show(boolean force) {
        long now = clock.getAsLong();
        if (!force && (tasksOnly || shown && now - lastShown < INTERVAL_MS)) {
            return;
        }
        shown = true;
        lastShown = now;
        if (total > 0) {
            int percent = (int) Math.min(100, 100L * done / total);
            sink.accept(MESSAGE_KEY, new Object[] { url, task, percent, done, total });
        } else {
            sink.accept(MESSAGE_KEY_UNKNOWN_TOTAL, new Object[] { url, task, done });
        }
    }
}
