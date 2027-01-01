package org.gephi.io.processor.plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphModel;
import org.gephi.io.importer.api.EdgeDirection;
import org.gephi.io.importer.api.EdgeDraft;
import org.gephi.io.importer.api.EdgeMergeStrategy;
import org.gephi.io.importer.api.Issue;
import org.gephi.io.importer.api.NodeDraft;
import org.gephi.io.importer.impl.EdgeDraftImpl;
import org.gephi.io.importer.impl.ImportContainerImpl;
import org.gephi.io.importer.impl.NodeDraftImpl;
import org.gephi.io.processor.spi.ProcessorConfigurationException;
import org.gephi.project.api.Workspace;
import org.gephi.project.impl.WorkspaceImpl;
import org.junit.Assert;
import org.junit.Test;

public class AppendProcessorTest {

    @Test
    public void testAppendToSuppliedWorkspace() {
        Workspace workspace = new WorkspaceImpl(null, 1);

        ImportContainerImpl firstContainer = new ImportContainerImpl();
        firstContainer.addNode(new NodeDraftImpl(firstContainer, "1", 1));
        firstContainer.addNode(new NodeDraftImpl(firstContainer, "99", 99));

        AppendProcessor processor = new AppendProcessor();
        processor.setContainers(new ImportContainerImpl[] {firstContainer});
        processor.setWorkspace(workspace);
        processor.process();

        ImportContainerImpl secondContainer = new ImportContainerImpl();
        secondContainer.addNode(new NodeDraftImpl(secondContainer, "1", 1));
        secondContainer.addNode(new NodeDraftImpl(secondContainer, "2", 2));

        processor = new AppendProcessor();
        processor.setContainers(new ImportContainerImpl[] {secondContainer});
        processor.setWorkspace(workspace);
        processor.process();

        // Node "99" only exists in the first container: still present after the second append proves
        // elements are merged by id rather than the workspace being reset to the last-processed container.
        GraphModel graphModel = workspace.getLookup().lookup(GraphModel.class);
        Graph graph = graphModel.getGraph();
        Assert.assertEquals(3, graph.getNodeCount());
        Assert.assertNotNull(graph.getNode("1"));
        Assert.assertNotNull(graph.getNode("2"));
        Assert.assertNotNull(graph.getNode("99"));
    }

    @Test
    public void testSourceIsSetOnSuppliedWorkspace() {
        Workspace workspace = new WorkspaceImpl(null, 1);

        ImportContainerImpl container = new ImportContainerImpl();
        NodeDraft nodeDraft = new NodeDraftImpl(container, "1", 1);
        container.addNode(nodeDraft);
        container.setSource("some-file.gexf");

        AppendProcessor processor = new AppendProcessor();
        processor.setContainers(new ImportContainerImpl[] {container});
        processor.setWorkspace(workspace);
        processor.process();

        Assert.assertEquals("some-file.gexf", workspace.getSource());
    }

    @Test
    public void testRowOfOtherDirectednessIsSkippedWhicheverWayItIsListed() {
        Workspace uv = new WorkspaceImpl(null, 1);
        appendEdge(uv, "u", "v", true, 1, EdgeMergeStrategy.SUM);
        AppendProcessor uvProcessor = appendEdge(uv, "u", "v", false, 2, EdgeMergeStrategy.SUM);

        Workspace vu = new WorkspaceImpl(null, 2);
        appendEdge(vu, "u", "v", true, 1, EdgeMergeStrategy.SUM);
        AppendProcessor vuProcessor = appendEdge(vu, "v", "u", false, 2, EdgeMergeStrategy.SUM);

        Workspace directedRow = new WorkspaceImpl(null, 3);
        appendEdge(directedRow, "u", "v", false, 1, EdgeMergeStrategy.SUM);
        AppendProcessor directedRowProcessor = appendEdge(directedRow, "u", "v", true, 2, EdgeMergeStrategy.SUM);

        Assert.assertEquals(List.of("directed 1.0"), edgesBetweenUAndV(uv));
        Assert.assertEquals(List.of("directed 1.0"), edgesBetweenUAndV(vu));
        Assert.assertEquals(List.of("undirected 1.0"), edgesBetweenUAndV(directedRow));
        Assert.assertTrue(hasWarning(uvProcessor));
        Assert.assertTrue(hasWarning(vuProcessor));
        Assert.assertTrue(hasWarning(directedRowProcessor));
    }

    /**
     * Appends one edge between the nodes "u" and "v" to the workspace, as a file with a single row would.
     */
    private static AppendProcessor appendEdge(Workspace workspace, String source, String target, boolean directed,
                                              double weight, EdgeMergeStrategy strategy) {
        ImportContainerImpl container = new ImportContainerImpl();
        NodeDraftImpl sourceDraft = new NodeDraftImpl(container, source, 1);
        NodeDraftImpl targetDraft = new NodeDraftImpl(container, target, 2);
        container.addNode(sourceDraft);
        container.addNode(targetDraft);
        EdgeDraftImpl edge = container.factory().newEdgeDraft(source + "-" + target + "-" + weight);
        edge.setSource(sourceDraft);
        edge.setTarget(targetDraft);
        edge.setDirection(directed ? EdgeDirection.DIRECTED : EdgeDirection.UNDIRECTED);
        edge.setWeight(weight);
        container.addEdge(edge);
        container.setEdgesMergeStrategy(strategy);

        AppendProcessor processor = new AppendProcessor();
        processor.setContainers(new ImportContainerImpl[] {container});
        processor.setWorkspace(workspace);
        processor.process();
        return processor;
    }

    private static List<String> edgesBetweenUAndV(Workspace workspace) {
        Graph graph = workspace.getLookup().lookup(GraphModel.class).getGraph();
        List<String> edges = new ArrayList<>();
        for (Edge edge : graph.getEdges()) {
            edges.add((edge.isDirected() ? "directed " : "undirected ") + edge.getWeight());
        }
        Collections.sort(edges);
        return edges;
    }

    private static boolean hasWarning(AppendProcessor processor) {
        return processor.getReport().getIssuesList(Integer.MAX_VALUE).stream()
            .anyMatch(issue -> issue.getLevel() == Issue.Level.WARNING);
    }

    @Test
    public void testAppendWithRemovedSelfLoopsStillImports() {
        Workspace workspace = new WorkspaceImpl(null, 1);

        ImportContainerImpl container = new ImportContainerImpl();
        NodeDraft a = new NodeDraftImpl(container, "a", 1);
        NodeDraft b = new NodeDraftImpl(container, "b", 2);
        container.addNode(a);
        container.addNode(b);
        EdgeDraft loop = new EdgeDraftImpl(container, "e1");
        loop.setSource(a);
        loop.setTarget(a);
        container.addEdge(loop);
        EdgeDraft edge = new EdgeDraftImpl(container, "e2");
        edge.setSource(a);
        edge.setTarget(b);
        container.addEdge(edge);
        // Self loops are unchecked in the import report after the file was loaded
        container.setAllowSelfLoop(false);

        AppendProcessor processor = new AppendProcessor();
        processor.setContainers(new ImportContainerImpl[] {container});
        processor.setWorkspace(workspace);
        container.setReport(processor.getReport());
        container.closeLoader();
        try {
            processor.process();
        } catch (ProcessorConfigurationException e) {
            Assert.fail("Removed self-loops must not be treated as a configuration mismatch: " + e.getMessage());
        }

        Graph graph = workspace.getLookup().lookup(GraphModel.class).getGraph();
        Assert.assertEquals(2, graph.getNodeCount());
        Assert.assertEquals(1, graph.getEdgeCount());
    }
}
