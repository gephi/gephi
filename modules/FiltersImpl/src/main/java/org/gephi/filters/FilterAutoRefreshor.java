/*
Copyright 2008-2010 Gephi
Authors : Mathieu Bastian <mathieu.bastian@gephi.org>
Website : http://www.gephi.org

This file is part of Gephi.

DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS HEADER.

Copyright 2011 Gephi Consortium. All rights reserved.

The contents of this file are subject to the terms of either the GNU
General Public License Version 3 only ("GPL") or the Common
Development and Distribution License("CDDL") (collectively, the
"License"). You may not use this file except in compliance with the
License. You can obtain a copy of the License at
http://gephi.org/about/legal/license-notice/
or /cddl-1.0.txt and /gpl-3.0.txt. See the License for the
specific language governing permissions and limitations under the
License.  When distributing the software, include this License Header
Notice in each file and include the License files at
/cddl-1.0.txt and /gpl-3.0.txt. If applicable, add the following below the
License Header, with the fields enclosed by brackets [] replaced by
your own identifying information:
"Portions Copyrighted [year] [name of copyright owner]"

If you wish your version of this file to be governed by only the CDDL
or only the GPL Version 3, indicate your decision by adding
"[Contributor] elects to include this software in this distribution
under the [CDDL or GPL Version 3] license." If you do not indicate a
single choice of license, a recipient has the option to distribute
your version of this file under either the CDDL, the GPL Version 3 or
to extend the choice of license to its licensees as provided above.
However, if you add GPL Version 3 code and therefore, elected the GPL
Version 3 license, then the option applies only if the new code is
made subject to such option by the copyright holder.

Contributor(s):

Portions Copyrighted 2011 Gephi Consortium.
 */

package org.gephi.filters;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.gephi.filters.api.Query;
import org.gephi.graph.api.GraphModel;
import org.gephi.graph.api.GraphObserver;
import org.openide.util.Exceptions;

/**
 * @author Mathieu Bastian
 */
public class FilterAutoRefreshor extends Thread {

    private static final int TIMER = 1000;
    private final GraphModel graphModel;
    private final FilterModelImpl filterModel;
    // Destroyed by this thread, as it waits for the graph's write lock
    private final Queue<GraphObserver> disabledObservers = new ConcurrentLinkedQueue<>();
    private volatile GraphObserver observer;
    private volatile boolean running = true;

    public FilterAutoRefreshor(FilterModelImpl filterModel, GraphModel graphModel) {
        super("Filter Auto-Refresh - " + filterModel.getWorkspace().toString());
        setDaemon(true);
        this.graphModel = graphModel;
        this.filterModel = filterModel;
        start();
    }

    @Override
    public void run() {
        while (running) {
            try {
                destroyDisabledObservers();
                GraphObserver currentObserver = observer;
                if (currentObserver != null && currentObserver.hasGraphChanged()) {
                    manualRefresh();
                }
                Thread.sleep(TIMER);
            } catch (InterruptedException ex) {
                Exceptions.printStackTrace(ex);
            }
        }
    }

    public synchronized void setEnable(boolean enable) {
        if (enable) {
            if (observer == null) {
                observer = graphModel.createGraphObserver(graphModel.getGraph(), false);
            }
        } else if (observer != null) {
            disabledObservers.add(observer);
            observer = null;
        }
    }

    public synchronized void setRunning(boolean running) {
        this.running = running;
        if (!running) {
            destroyDisabledObservers();
            if (observer != null && !observer.isDestroyed()) {
                observer.destroy();
                observer = null;
            }
        }
    }

    private void destroyDisabledObservers() {
        GraphObserver disabled;
        while ((disabled = disabledObservers.poll()) != null) {
            if (!disabled.isDestroyed()) {
                disabled.destroy();
            }
        }
    }

    public void manualRefresh() {
        //Read each once: the filter can be cleared from another thread between two reads
        FilterThread filterThread = filterModel.getFilterThread();
        Query currentQuery = filterModel.getCurrentQuery();
        if (filterThread != null && currentQuery != null) {
            filterThread.setRootQuery((AbstractQueryImpl) currentQuery);
        }
    }
}
