/*
Copyright 2008-2011 Gephi
Authors : Mathieu Bastian <mathieu.bastian@gephi.org>, Sébastien Heymann <sebastien.heymann@gephi.org>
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.gephi.filters.api.FilterLibrary;
import org.gephi.filters.api.FilterModel;
import org.gephi.filters.api.Query;
import org.gephi.filters.spi.Filter;
import org.gephi.filters.spi.FilterBuilder;
import org.gephi.graph.api.GraphController;
import org.gephi.graph.api.GraphModel;
import org.gephi.graph.api.GraphView;
import org.gephi.project.api.Workspace;
import org.gephi.project.spi.Model;
import org.openide.util.Lookup;

/**
 * @author Mathieu Bastian
 */
public class FilterModelImpl implements FilterModel, Model {

    private final FilterLibraryImpl filterLibraryImpl;
    private final LinkedList<Query> queries;
    private final GraphModel graphModel;
    private final Workspace workspace;
    private final FilterAutoRefreshor autoRefreshor;
    private volatile FilterThread filterThread;
    private Query currentQuery;
    private boolean filtering;
    private boolean selecting;
    private final AtomicReference<GraphView> currentResult;
    private boolean autoRefresh;
    //Listeners
    private final List<ChangeListener> listeners;

    public FilterModelImpl(Workspace workspace) {
        this.workspace = workspace;
        filterLibraryImpl = new FilterLibraryImpl(workspace);
        queries = new LinkedList<>();
        listeners = new CopyOnWriteArrayList<>();
        currentResult = new AtomicReference<>();
        autoRefresh = true;

        graphModel = Lookup.getDefault().lookup(GraphController.class).getGraphModel(workspace);
        autoRefreshor = new FilterAutoRefreshor(this, graphModel);
    }

    @Override
    public FilterLibrary getLibrary() {
        return filterLibraryImpl;
    }

    @Override
    public Query[] getQueries() {
        return queries.toArray(new Query[0]);
    }

    public boolean hasQuery(Query query) {
        for (Query q : getQueries()) {
            if (q == query) {
                return true;
            }
        }
        return false;
    }

    public void addFirst(Query function) {
        updateParameters(function);
        queries.addFirst(function);
        currentQuery = function;
        fireChangeEvent();
    }

    public void addLast(Query function) {
        updateParameters(function);
        queries.addLast(function);
        fireChangeEvent();
    }

    public void set(int index, Query function) {
        queries.set(index, function);
    }

    public void remove(Query query) {
        if (query == currentQuery) {
            currentQuery = query.getParent();
        }
        queries.remove(query);
        destroyQuery(query);
        fireChangeEvent();
    }

    public void rename(Query query, String name) {
        query.setName(name);
        fireChangeEvent();
    }

    public void setSubQuery(Query query, Query subQuery) {
        updateParameters(subQuery);

        //Clean
        queries.remove(subQuery);
        if (subQuery.getParent() != null) {
            ((AbstractQueryImpl) subQuery.getParent()).removeSubQuery(subQuery);
        }
        if (subQuery == currentQuery) {
            currentQuery = ((AbstractQueryImpl) query).getRoot();
        }

        //Set
        AbstractQueryImpl impl = (AbstractQueryImpl) query;
        impl.addSubQuery(subQuery);
        fireChangeEvent();
        autoRefreshor.manualRefresh();
    }

    public void removeSubQuery(Query query, Query parent) {
        AbstractQueryImpl impl = (AbstractQueryImpl) parent;
        impl.removeSubQuery(query);
        ((AbstractQueryImpl) query).setParent(null);
        if (query == currentQuery) {
            currentQuery = parent;
        }
        fireChangeEvent();
        autoRefreshor.manualRefresh();
    }

    public int getIndex(Query function) {
        int i = 0;
        for (Query f : queries) {
            if (f == function) {
                return i;
            }
            i++;
        }
        return -1;
    }

    @Override
    public boolean isFiltering() {
        return currentQuery != null && filtering;
    }

    @Override
    public boolean isSelecting() {
        return currentQuery != null && selecting;
    }

    @Override
    public boolean isRunning() {
        FilterThread thread = filterThread;
        return thread != null && thread.isBusy();
    }

    /**
     * Atomically updates the filtering/selecting flags together with the current query, firing a single
     * change event if any of them actually changed. Doing this in one step (rather than setting the flags
     * and the current query separately) avoids notifying listeners with a transiently inconsistent state
     * (e.g. the new filtering/selecting flag paired with the previous current query).
     */
    void setFilterState(boolean filtering, boolean selecting, Query currentQuery) {
        if (filtering) {
            selecting = false;
        } else if (selecting) {
            filtering = false;
        }
        if (currentQuery != null) {
            currentQuery = ((AbstractQueryImpl) currentQuery).getRoot();
        }
        boolean changed =
            this.filtering != filtering || this.selecting != selecting || this.currentQuery != currentQuery;
        this.filtering = filtering;
        this.selecting = selecting;
        this.currentQuery = currentQuery;
        if (changed) {
            fireChangeEvent();
        }
    }

    @Override
    public boolean isAutoRefresh() {
        return autoRefresh;
    }

    public void setAutoRefresh(boolean autoRefresh) {
        this.autoRefresh = autoRefresh;
        fireChangeEvent();
        if (!autoRefresh) {
            autoRefreshor.setEnable(false);
        } else if (autoRefresh && currentResult.get() != null) {
            autoRefreshor.setEnable(true);
        }
    }

    @Override
    public Query getCurrentQuery() {
        return currentQuery;
    }

    public void setCurrentQuery(Query currentQuery) {
        if (currentQuery != null) {
            currentQuery = ((AbstractQueryImpl) currentQuery).getRoot();
        }
        if (this.currentQuery != currentQuery) {
            this.currentQuery = currentQuery;
            fireChangeEvent();
        }
    }

    public void updateParameters(Query query) {
        if (query instanceof FilterQueryImpl) {
            ((FilterQueryImpl) query).updateParameters();
            fireChangeEvent();
        }
    }

    public Query getQuery(Filter filter) {
        for (Query q : getAllQueries()) {
            if (filter == q.getFilter()) {
                return q;
            }
        }
        return null;
    }

    public Query[] getAllQueries() {
        List<Query> result = new ArrayList<>();
        LinkedList<Query> stack = new LinkedList<>();
        stack.addAll(queries);
        while (!stack.isEmpty()) {
            Query q = stack.pop();
            result.add(q);
            stack.addAll(Arrays.asList(q.getChildren()));
        }
        return result.toArray(new Query[0]);
    }

    public FilterThread getFilterThread() {
        return filterThread;
    }

    public void setFilterThread(FilterThread filterThread) {
        this.filterThread = filterThread;
    }

    public FilterAutoRefreshor getAutoRefreshor() {
        return autoRefreshor;
    }

    public GraphView getCurrentResult() {
        return currentResult.get();
    }

    /**
     * Stops the filter thread and replaces it with <code>next</code>, which may be null. A pass applies its result
     * with {@link #applyResult}, under the same lock, so once this returns the stopped thread can't apply anymore.
     * Takes no graph lock, so it doesn't wait for a graph writer, and fires nothing: call {@link #resultChanged()}
     * after clearing the result.
     *
     * @return the cleared result, or null
     */
    synchronized GraphView replaceFilterThread(FilterThread next, boolean clearResult) {
        if (filterThread != null) {
            filterThread.setRunning(false);
        }
        filterThread = next;
        return clearResult ? currentResult.getAndSet(null) : null;
    }

    /**
     * Makes <code>view</code> the current result and runs <code>show</code>, unless <code>pass</code> was stopped.
     * Both run under the lock {@link #replaceFilterThread} stops threads under, so <code>show</code> must not wait
     * for the graph's lock or the EDT. Fires nothing: call {@link #resultChanged()} after an applied result, holding
     * no lock.
     *
     * @return the view no longer used: the previous result, or <code>view</code> itself if the pass was stopped
     */
    synchronized GraphView applyResult(FilterThread pass, GraphView view, Runnable show) {
        if (!pass.isRunning()) {
            return view;
        }
        show.run();
        return currentResult.getAndSet(view);
    }

    /**
     * Notifies listeners the result changed and enables or disables auto-refresh to match. Call it holding no lock,
     * as listeners may take the graph's lock or wait for the EDT, and creating the auto-refresh observer takes the
     * graph's write lock.
     */
    void resultChanged() {
        fireChangeEvent();
        //Under the refreshor's lock, so a result cleared meanwhile leaves the observer disabled
        synchronized (autoRefreshor) {
            autoRefreshor.setEnable(autoRefresh && currentResult.get() != null);
        }
    }

    public GraphModel getGraphModel() {
        return graphModel;
    }

    @Override
    public Workspace getWorkspace() {
        return workspace;
    }

    public void destroy() {
        if (filterThread != null) {
            filterThread.setRunning(false);
        }
        autoRefreshor.setRunning(false);
        currentResult.set(null);
        listeners.clear();
        for (Query q : queries) {
            destroyQuery(q);
        }
    }

    private void destroyQuery(Query query) {
        if (query instanceof AbstractQueryImpl) {
            AbstractQueryImpl absQuery = (AbstractQueryImpl) query;
            for (Query q : absQuery.getDescendantsAndSelf()) {
                if (q instanceof FilterQueryImpl) {
                    Filter f = q.getFilter();
                    FilterBuilder builder = q.getBuilder();
                    if (builder != null) {
                        builder.destroy(f);
                    }
                }
            }
        }
    }

    //EVENTS
    @Override
    public void addChangeListener(ChangeListener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    @Override
    public void removeChangeListener(ChangeListener listener) {
        listeners.remove(listener);
    }

    void fireChangeEvent() {
        ChangeEvent evt = new ChangeEvent(this);
        for (ChangeListener l : listeners) {
            l.stateChanged(evt);
        }
    }
}
