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

import java.beans.PropertyEditorManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.gephi.filters.FilterThread.PropertyModifier;
import org.gephi.filters.api.FilterController;
import org.gephi.filters.api.FilterModel;
import org.gephi.filters.api.PropertyExecutor;
import org.gephi.filters.api.Query;
import org.gephi.filters.api.Range;
import org.gephi.filters.spi.EdgeFilter;
import org.gephi.filters.spi.ElementFilter;
import org.gephi.filters.spi.Filter;
import org.gephi.filters.spi.FilterBuilder;
import org.gephi.filters.spi.FilterProperty;
import org.gephi.filters.spi.NodeFilter;
import org.gephi.filters.spi.Operator;
import org.gephi.graph.api.Column;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphController;
import org.gephi.graph.api.GraphModel;
import org.gephi.graph.api.GraphView;
import org.gephi.graph.api.Node;
import org.gephi.graph.api.Origin;
import org.gephi.project.api.ProjectController;
import org.gephi.project.api.Workspace;
import org.gephi.project.api.WorkspaceInformation;
import org.gephi.project.api.WorkspaceListener;
import org.gephi.project.spi.Controller;
import org.gephi.utils.progress.Progress;
import org.gephi.utils.progress.ProgressTicket;
import org.gephi.utils.progress.ProgressTicketProvider;
import org.gephi.visualization.api.VisualizationController;
import org.openide.util.Lookup;
import org.openide.util.NbBundle;
import org.openide.util.lookup.ServiceProvider;
import org.openide.util.lookup.ServiceProviders;

/**
 * @author Mathieu Bastian
 */
@ServiceProviders({
    @ServiceProvider(service = FilterController.class),
    @ServiceProvider(service = Controller.class),
    @ServiceProvider(service = PropertyExecutor.class)})
public class FilterControllerImpl implements FilterController, PropertyExecutor, Controller<FilterModelImpl> {

    private final ExecutorService viewDestroyer = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Filter View Destroyer");
        thread.setDaemon(true);
        return thread;
    });

    public FilterControllerImpl() {
        //Register range editor
        PropertyEditorManager.registerEditor(Range.class, RangePropertyEditor.class);
        PropertyEditorManager.registerEditor(Column.class, AttributeColumnPropertyEditor.class);
        PropertyEditorManager.registerEditor(Set.class, GenericPropertyEditor.class);
        PropertyEditorManager.registerEditor(Number.class, GenericPropertyEditor.class);

        //Model management
        ProjectController pc = Lookup.getDefault().lookup(ProjectController.class);
        pc.addWorkspaceListener(new WorkspaceListener() {

            @Override
            public void initialize(Workspace workspace) {
            }

            @Override
            public void select(Workspace workspace) {
            }

            @Override
            public void unselect(Workspace workspace) {
            }

            @Override
            public void close(Workspace workspace) {
                FilterModelImpl m = (FilterModelImpl) workspace.getLookup().lookup(FilterModel.class);
                if (m != null) {
                    GraphView previousResult;
                    //Stop the filter thread before clearing the result, so a pass can't apply after the clear
                    synchronized (m) {
                        FilterThread filterThread = m.getFilterThread();
                        if (filterThread != null) {
                            filterThread.setRunning(false);
                        }
                        previousResult = m.swapCurrentResult(null);
                    }
                    if (previousResult != null) {
                        m.fireChangeEvent();
                    }
                    m.updateAutoRefresh();
                    if (previousResult != null && m.getGraphModel() != null) {
                        m.getGraphModel().destroyView(previousResult);
                    }
                    m.destroy();
                }
            }

            @Override
            public void disable() {
            }
        });
    }

    @Override
    public FilterModelImpl newModel(Workspace workspace) {
        return new FilterModelImpl(workspace);
    }

    @Override
    public Class<FilterModelImpl> getModelClass() {
        return FilterModelImpl.class;
    }

    @Override
    public FilterModelImpl getModel(Workspace workspace) {
        return Controller.super.getModel(workspace);
    }

    @Override
    public FilterModelImpl getModel() {
        return Controller.super.getModel();
    }

    @Override
    public Query createQuery(FilterBuilder builder) {
        Filter filter = builder.getFilter(getModel().getWorkspace());
        if (filter instanceof Operator) {
            return new OperatorQueryImpl((Operator) filter);
        }
        return new FilterQueryImpl(builder, filter);
    }

    @Override
    public Query createQuery(Filter filter) {
        if (filter instanceof Operator) {
            return new OperatorQueryImpl((Operator) filter);
        }
        return new FilterQueryImpl(null, filter);
    }

    @Override
    public void add(Query query) {
        FilterModelImpl model = getModel();

        AbstractQueryImpl absQuery = ((AbstractQueryImpl) query);
        absQuery = absQuery.getRoot();
        if (!model.hasQuery(absQuery)) {
            model.addFirst(absQuery);

            //Init filters with default graph
            Graph graph;
            if (model.getGraphModel() != null) {
                graph = model.getGraphModel().getGraph();
            } else {
                GraphModel graphModel =
                    Lookup.getDefault().lookup(GraphController.class).getGraphModel(model.getWorkspace());
                graph = graphModel.getGraph();
            }

            for (Query q : query.getDescendantsAndSelf()) {
                Filter filter = q.getFilter();
                if (filter instanceof NodeFilter || filter instanceof EdgeFilter || filter instanceof ElementFilter) {
                    FilterProcessor filterProcessor = new FilterProcessor();
                    filterProcessor.init(filter, graph);
                }
            }
        }
    }

    @Override
    public void remove(Query query) {
        FilterModelImpl model = getModel();
        if (model.getCurrentQuery() == query) {
            if (model.isSelecting()) {
                selectVisible(null);
            } else {
                filterVisible(null);
            }
        }
        query = ((AbstractQueryImpl) query).getRoot();
        model.remove(query);
    }

    @Override
    public void rename(Query query, String name) {
        FilterModelImpl model = getModel();
        model.rename(query, name);
    }

    @Override
    public void setSubQuery(Query query, Query subQuery) {
        FilterModelImpl model = getModel();
        //Init subquery when new filter
        if (subQuery.getParent() == null && subQuery != model.getCurrentQuery()) {
            Graph graph;
            if (model != null && model.getGraphModel() != null) {
                graph = model.getGraphModel().getGraph();
            } else {
                GraphModel graphModel =
                    Lookup.getDefault().lookup(GraphController.class).getGraphModel(model.getWorkspace());
                graph = graphModel.getGraph();
            }
            Filter filter = subQuery.getFilter();
            if (filter instanceof NodeFilter || filter instanceof EdgeFilter || filter instanceof ElementFilter) {
                FilterProcessor filterProcessor = new FilterProcessor();
                filterProcessor.init(filter, graph);
            }
        }

        model.setSubQuery(query, subQuery);
    }

    @Override
    public void removeSubQuery(Query query, Query parent) {
        getModel().removeSubQuery(query, parent);
    }

    @Override
    public void filterVisible(Query query) {
        FilterModelImpl model = getModel();
        // Skip only if the active FilterThread was actually started for this
        // query. Checking model.getCurrentQuery() alone is unreliable: when a
        // new query is added, FilterModelImpl.addFirst() updates currentQuery
        // before the UI has had a chance to start a new FilterThread for it,
        // which previously caused the new query to never be filtered.
        FilterThread currentThread = model.getFilterThread();
        if (query != null && model.isFiltering() && currentThread != null
            && currentThread.getInitialQuery() == query) {
            return;
        }
        model.setFilterState(query != null, false, query);

        GraphView previousResult = null;
        //A filter pass applies its result holding the model's lock, so once this block has stopped it, it can't
        synchronized (model) {
            if (currentThread != null) {
                currentThread.setRunning(false);
                model.setFilterThread(null);
            }
            if (query != null) {
                FilterThread filterThread = new FilterThread(model, (AbstractQueryImpl) query);
                model.setFilterThread(filterThread);
                filterThread.setRootQuery((AbstractQueryImpl) query);
                filterThread.start();
            } else {
                previousResult = model.swapCurrentResult(null);
            }
        }
        if (query == null) {
            model.getGraphModel().setVisibleView(null);
            if (previousResult != null) {
                model.fireChangeEvent();
            }
            model.updateAutoRefresh();
            destroyLater(model.getGraphModel(), previousResult);
        }
        fireIfStoppedWhileRunning(model, currentThread);
    }

    /**
     * Destroys the view on another thread, as it waits for the graph's write lock.
     */
    private void destroyLater(GraphModel graphModel, GraphView previousResult) {
        if (previousResult != null) {
            viewDestroyer.execute(() -> graphModel.destroyView(previousResult));
        }
    }

    /**
     * A stopped filter thread doesn't fire the event telling the model is no longer running, so this does it when
     * no new thread took over.
     */
    private static void fireIfStoppedWhileRunning(FilterModelImpl model, FilterThread stoppedThread) {
        if (stoppedThread != null && !model.isRunning()) {
            model.fireChangeEvent();
        }
    }

    @Override
    public GraphView filter(Query query) {
        FilterModelImpl model = getModel();
        FilterProcessor processor = new FilterProcessor();
        GraphModel graphModel = model.getGraphModel();
        Graph result = processor.process((AbstractQueryImpl) query, graphModel);
        return result.getView();
    }

    @Override
    public void selectVisible(Query query) {
        FilterModelImpl model = getModel();
        // Same rationale as filterVisible: only skip when an active FilterThread
        // was actually started for this query.
        FilterThread currentThread = model.getFilterThread();
        if (query != null && model.isSelecting() && currentThread != null
            && currentThread.getInitialQuery() == query) {
            return;
        }
        model.setFilterState(false, query != null, query);

        GraphView previousResult;
        //As in filterVisible(), so a stopped pass can't apply its selection after this
        synchronized (model) {
            if (currentThread != null) {
                currentThread.setRunning(false);
                model.setFilterThread(null);
            }

            previousResult = model.swapCurrentResult(null);

            if (query != null) {
                FilterThread filterThread = new FilterThread(model, (AbstractQueryImpl) query);
                model.setFilterThread(filterThread);
                filterThread.setRootQuery((AbstractQueryImpl) query);
                filterThread.start();
            }
        }
        model.getGraphModel().setVisibleView(null);
        if (previousResult != null) {
            model.fireChangeEvent();
        }
        model.updateAutoRefresh();
        destroyLater(model.getGraphModel(), previousResult);

        if (query == null) {
            VisualizationController visController = Lookup.getDefault().lookup(VisualizationController.class);
            if (visController != null) {
                visController.resetSelection();
            }
        }
        fireIfStoppedWhileRunning(model, currentThread);
    }

    @Override
    public void exportToColumn(String title, Query query) {
        FilterModelImpl model = getModel();
        Graph result;
        GraphView processedView = null;
        if (model.getCurrentQuery() == query) {
            GraphView view = model.getCurrentResult();
            if (view == null) {
                return;
            }
            result = model.getGraphModel().getGraph(view);
        } else {
            FilterProcessor processor = new FilterProcessor();
            GraphModel graphModel = model.getGraphModel();
            result = processor.process((AbstractQueryImpl) query, graphModel);
            processedView = result.getView();
        }
        Column nodeCol = result.getModel().getNodeTable().getColumn("filter_" + title);
        if (nodeCol == null) {
            nodeCol = result.getModel().getNodeTable()
                .addColumn("filter_" + title, title, Boolean.class, Origin.DATA, Boolean.FALSE, true);
        }
        Column edgeCol = result.getModel().getEdgeTable().getColumn("filter_" + title);
        if (edgeCol == null) {
            edgeCol = result.getModel().getEdgeTable()
                .addColumn("filter_" + title, title, Boolean.class, Origin.DATA, Boolean.FALSE, true);
        }

        result.writeLock();
        try {
            for (Node n : result.getNodes()) {
                n.setAttribute(nodeCol, Boolean.TRUE);
            }
            for (Edge e : result.getEdges()) {
                e.setAttribute(edgeCol, Boolean.TRUE);
            }
        } finally {
            result.writeUnlock();
            result.readUnlockAll();
            if (processedView != null && !processedView.isMainView() && !processedView.isDestroyed()) {
                model.getGraphModel().destroyView(processedView);
            }
        }
        //StatusDisplayer.getDefault().setStatusText(NbBundle.getMessage(FilterControllerImpl.class, "FilterController.exportToColumn.status", title));
    }

    @Override
    public void exportToNewWorkspace(Query query) {
        FilterModelImpl model = getModel();

        //A fresh, private view (query isn't the model's current one) can be computed
        //up front - nothing else references it, so nothing can race it. The model's
        //cached current-result view, on the other hand, is shared and can be destroyed
        //by a concurrent filter pass, so it's deliberately NOT fetched here: see below.
        Graph precomputedResult = null;
        if (model.getCurrentQuery() != query) {
            FilterProcessor processor = new FilterProcessor();
            GraphModel graphModel = model.getGraphModel();
            precomputedResult = processor.process((AbstractQueryImpl) query, graphModel);
        }

        final Graph fixedResult = precomputedResult;
        new Thread(new Runnable() {

            @Override
            public void run() {
                ProgressTicketProvider progressProvider = Lookup.getDefault().lookup(ProgressTicketProvider.class);
                ProgressTicket ticket = null;
                if (progressProvider != null) {
                    String msg =
                        NbBundle.getMessage(FilterControllerImpl.class, "FilterController.exportToNewWorkspace.task");
                    ticket = progressProvider.createTicket(msg, null);
                }
                Progress.start(ticket);
                try {
                    ProjectController pc = Lookup.getDefault().lookup(ProjectController.class);
                    Workspace newWorkspace = pc.newWorkspace(pc.getCurrentProject(),
                        model.getGraphModel().getConfiguration().copy());
                    GraphModel graphModel =
                        Lookup.getDefault().lookup(GraphController.class).getGraphModel(newWorkspace);
                    Graph graph = graphModel.getGraph();

                    //Fetched as late as possible, immediately before locking it: any work
                    //done between reading the model's cached result and locking it is a
                    //window for a concurrent filter pass to destroy this exact view.
                    Graph graphView = fixedResult;
                    if (graphView == null) {
                        GraphView view = model.getCurrentResult();
                        if (view == null) {
                            return;
                        }
                        graphView = model.getGraphModel().getGraph(view);
                    }

                    graphView.readLock();
                    //A view destroyed while waiting for the lock may no longer follow the graph, the model's
                    //current result replaced it
                    while (fixedResult == null && graphView.getView().isDestroyed()) {
                        GraphView current = model.getCurrentResult();
                        if (current == graphView.getView()) {
                            break;
                        }
                        graphView.readUnlock();
                        if (current == null) {
                            return;
                        }
                        graphView = model.getGraphModel().getGraph(current);
                        graphView.readLock();
                    }
                    try {
                        graph.writeLock();
                        try {
                            graphModel.bridge().copyNodes(graphView.getNodes().toArray());
                            List<Edge> edgesToRemove = new ArrayList<>();
                            for (Edge edge : graph.getEdges()) {
                                if (!graphView.hasEdge(edge.getId())) {
                                    edgesToRemove.add(edge);
                                }
                            }
                            if (!edgesToRemove.isEmpty()) {
                                graph.removeAllEdges(edgesToRemove);
                            }
                        } finally {
                            graph.writeUnlock();
                            graph.readUnlockAll();
                        }
                    } finally {
                        graphView.readUnlockAll();
                    }

                    String workspaceName = newWorkspace.getLookup().lookup(WorkspaceInformation.class).getName();
                    //StatusDisplayer.getDefault().setStatusText(NbBundle.getMessage(FilterControllerImpl.class, "FilterController.exportToNewWorkspace.status", workspaceName));
                } finally {
                    Progress.finish(ticket);
                    if (fixedResult != null && !fixedResult.getView().isMainView()
                        && !fixedResult.getView().isDestroyed()) {
                        model.getGraphModel().destroyView(fixedResult.getView());
                    }
                }
            }
        }, "Export filter to workspace").start();
    }

    @Override
    public void exportToLabelVisible(Query query) {
        FilterModelImpl model = getModel();
        Graph result;
        GraphView processedView = null;
        if (model.getCurrentQuery() == query) {
            GraphView view = model.getCurrentResult();
            if (view == null) {
                return;
            }
            result = model.getGraphModel().getGraph(view);
        } else {
            FilterProcessor processor = new FilterProcessor();
            result = processor.process((AbstractQueryImpl) query, model.getGraphModel());
            processedView = result.getView();
        }
        Graph fullGraph = model.getGraphModel().getGraph();

        fullGraph.writeLock();
        try {
            for (Node n : fullGraph.getNodes()) {
                boolean inView = result.contains(n);
                n.getTextProperties().setVisible(inView);
            }
            for (Edge e : fullGraph.getEdges()) {
                boolean inView = result.contains(e);
                e.getTextProperties().setVisible(inView);
            }
        } finally {
            fullGraph.writeUnlock();
            fullGraph.readUnlockAll();
            if (processedView != null && !processedView.isMainView() && !processedView.isDestroyed()) {
                model.getGraphModel().destroyView(processedView);
            }
        }
    }

    @Override
    public void setAutoRefresh(boolean autoRefresh) {
        FilterModelImpl model = getModel();
        if (model != null) {
            model.setAutoRefresh(autoRefresh);
        }
    }

    @Override
    public void setCurrentQuery(Query query) {
        FilterModelImpl model = getModel();
        if (model != null) {
            model.setCurrentQuery(query);
        }
    }

    @Override
    public void setValue(FilterProperty property, Object value, Callback callback) {
        FilterModelImpl model = getModel();
        if (model != null) {
            Query query = model.getQuery(property.getFilter());
            if (query == null) {
                callback.setValue(value);
                return;
            }
            AbstractQueryImpl rootQuery = ((AbstractQueryImpl) query).getRoot();
            FilterThread filterThread;
            if ((filterThread = model.getFilterThread()) != null && model.getCurrentQuery() == rootQuery) {
                if (Thread.currentThread().equals(filterThread)) {
                    //Called inside of the thread, in init for instance. Update normally.
                    callback.setValue(value);
                    model.updateParameters(query);
                } else {
                    //The query is currently being filtered by the thread, or finished to do it
                    filterThread.addModifier(new PropertyModifier(query, property, value, callback));
                    filterThread.setRootQuery(rootQuery);
                }
            } else {
                //Update normally
                callback.setValue(value);
                model.updateParameters(query);
            }
        } else {
            callback.setValue(value);
        }
    }
}
