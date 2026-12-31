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

import java.util.Iterator;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.gephi.filters.api.PropertyExecutor.Callback;
import org.gephi.filters.api.Query;
import org.gephi.filters.spi.FilterProperty;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphModel;
import org.gephi.graph.api.GraphView;
import org.gephi.graph.api.Node;
import org.gephi.utils.progress.Progress;
import org.gephi.utils.progress.ProgressTicket;
import org.gephi.utils.progress.ProgressTicketProvider;
import org.gephi.visualization.api.VisualizationController;
import org.openide.util.Exceptions;
import org.openide.util.Lookup;
import org.openide.util.NbBundle;

/**
 * @author Mathieu Bastian
 */
public class FilterThread extends Thread {

    private final FilterModelImpl model;
    private final AtomicReference<AbstractQueryImpl> rootQuery;
    private final AbstractQueryImpl initialQuery;
    private final Object lock = new Object();
    private final boolean filtering;
    ConcurrentHashMap<String, PropertyModifier> modifiersMap;
    private volatile boolean running = true;
    // Number of queries set with setRootQuery() and number processed when the last one completed
    private final AtomicLong requested = new AtomicLong();
    private volatile long processed;

    public FilterThread(FilterModelImpl model, AbstractQueryImpl initialQuery) {
        super("Filter Thread - " + model.getWorkspace().toString());
        setDaemon(true);
        this.model = model;
        this.filtering = model.isFiltering();
        this.initialQuery = initialQuery;
        rootQuery = new AtomicReference<>();
        modifiersMap = new ConcurrentHashMap<>();
    }

    /**
     * Returns the query this thread was created to filter. Unlike
     * {@link #getRootQuery()}, this value is stable for the entire lifetime of
     * the thread and is not consumed when the worker loop picks up the query.
     */
    public AbstractQueryImpl getInitialQuery() {
        return initialQuery;
    }

    @Override
    public void run() {

        while (running) {
            long generation;
            AbstractQueryImpl q;
            // setRootQuery() updates both under the lock, so the query taken is the one of this generation
            synchronized (this.lock) {
                generation = requested.get();
                q = rootQuery.getAndSet(null);
            }
            if (q == null) {
                // Outside the lock, as it notifies listeners
                markProcessed(generation);
                synchronized (this.lock) {
                    // A query set after the generation was read is a newer generation, waiting would lose it
                    if (requested.get() == generation && running) {
                        try {
                            lock.wait();
                        } catch (InterruptedException ex) {
                            Exceptions.printStackTrace(ex);
                        }
                    }
                }
                // break rather than return, so that the property changes left below are still applied
                if (!running) {
                    break;
                }
                continue;
            }
            if (!running) {
                break;
            }
            ProgressTicket progressTicket = null;
            try {
                Query modifiedQuery = null;
                for (Iterator<PropertyModifier> itr = modifiersMap.values().iterator(); itr.hasNext(); ) {
                    PropertyModifier pm = itr.next();
                    itr.remove();
                    pm.callback.setValue(pm.value);
                    modifiedQuery = pm.query;
                }
                if (modifiedQuery != null) {
                    model.updateParameters(modifiedQuery);
                }

                //Progress
                ProgressTicketProvider progressTicketProvider =
                    Lookup.getDefault().lookup(ProgressTicketProvider.class);
                if (progressTicketProvider != null) {
                    String msg =
                        NbBundle.getMessage(FilterThread.class, "FilterThread.progress.taskName", q.getName());
                    progressTicket = progressTicketProvider.createTicket(msg, null);
                    Progress.start(progressTicket);
                }

                if (filtering) {
                    filter(q);
                } else {
                    select(q);
                }
            } catch (Exception e) {
                //Logged, so that a failing query doesn't stop the thread
                Exceptions.printStackTrace(e);
            } finally {
                Progress.finish(progressTicket);
                markProcessed(generation);
            }
        }
        //clear map
        Query q = null;
        for (PropertyModifier pm : modifiersMap.values()) {
            pm.callback.setValue(pm.value);
            q = pm.query;
        }
        modifiersMap.clear();
        if (q != null) {
            model.updateParameters(q);
        }
    }

    private void filter(AbstractQueryImpl query) {
        FilterProcessor processor = new FilterProcessor();
        GraphModel graphModel = model.getGraphModel();
        Graph result = processor.process(query, graphModel);
        GraphView view = result.getView();
        GraphView previousResult = null;
        boolean applied = false;
        //setVisibleView() takes the graph's read lock. Taking it first, outside the model's lock, means it is held
        //again without waiting below, so a stop never waits for a graph writer
        Graph graph = graphModel.getGraph();
        graph.readLock();
        try {
            synchronized (model) {
                //The controller stops this thread holding the model's lock before it clears or replaces the result
                if (running) {
                    graphModel.setVisibleView(view);
                    previousResult = model.swapCurrentResult(view);
                    applied = true;
                }
            }
        } finally {
            graph.readUnlock();
        }
        if (!applied) {
            graphModel.destroyView(view);
            return;
        }
        model.fireChangeEvent();
        model.updateAutoRefresh();
        if (previousResult != null) {
            graphModel.destroyView(previousResult);
        }
    }

    private void select(AbstractQueryImpl query) {
        FilterProcessor processor = new FilterProcessor();
        GraphModel graphModel = model.getGraphModel();
        Graph result = processor.process(query, graphModel);
        GraphView view = result.getView();
        VisualizationController visController = Lookup.getDefault().lookup(VisualizationController.class);
        //Read outside the model's lock, as they take the graph's read lock
        Node[] nodes = visController != null ? result.getNodes().toArray() : null;
        Edge[] edges = visController != null ? result.getEdges().toArray() : null;
        GraphView previousResult = null;
        boolean applied = false;
        synchronized (model) {
            //The controller stops this thread holding the model's lock before it clears or replaces the result
            if (running) {
                if (visController != null) {
                    visController.resetSelection();
                    visController.selectNodes(nodes);
                    visController.selectEdges(edges);
                }
                previousResult = model.swapCurrentResult(view);
                applied = true;
            }
        }
        if (!applied) {
            graphModel.destroyView(view);
            return;
        }
        model.fireChangeEvent();
        model.updateAutoRefresh();
        if (previousResult != null) {
            graphModel.destroyView(previousResult);
        }
    }

    public AbstractQueryImpl getRootQuery() {
        return rootQuery.get();
    }

    public void setRootQuery(AbstractQueryImpl rootQuery) {
        synchronized (this.lock) {
            requested.incrementAndGet();
            this.rootQuery.set(rootQuery);
            lock.notify();
        }
    }

    /**
     * Returns <code>true</code> while a query set with {@link #setRootQuery(AbstractQueryImpl)} hasn't been
     * processed yet.
     */
    public boolean isBusy() {
        return running && isAlive() && processed < requested.get();
    }

    private void markProcessed(long generation) {
        if (processed != generation) {
            processed = generation;
            // A stopped thread no longer matters to the model, which fired its own event when it was replaced
            if (running && !isBusy()) {
                model.fireChangeEvent();
            }
        }
    }

    public void setRunning(boolean running) {
        this.running = running;
        synchronized (this.lock) {
            lock.notify();
        }
    }

    public void addModifier(PropertyModifier modifier) {
        modifiersMap.put(modifier.property.getName(), modifier);
    }

    protected static class PropertyModifier {

        protected final Object value;
        protected final Callback callback;
        protected final FilterProperty property;
        protected final Query query;

        public PropertyModifier(Query query, FilterProperty property, Object value, Callback callback) {
            this.query = query;
            this.property = property;
            this.value = value;
            this.callback = callback;
        }
    }
}
