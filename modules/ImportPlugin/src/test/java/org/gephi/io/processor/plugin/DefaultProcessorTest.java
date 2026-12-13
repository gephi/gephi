package org.gephi.io.processor.plugin;

import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphModel;
import org.gephi.graph.api.Node;
import org.gephi.io.importer.api.EdgeDirection;
import org.gephi.io.importer.api.EdgeDirectionDefault;
import org.gephi.io.importer.api.EdgeMergeStrategy;
import org.gephi.io.importer.api.ElementIdType;
import org.gephi.io.importer.api.Issue;
import org.gephi.io.importer.api.MetadataDraft;
import org.gephi.io.importer.api.NodeDraft;
import org.gephi.io.importer.api.Report;
import org.gephi.io.importer.impl.EdgeDraftImpl;
import org.gephi.io.importer.impl.ImportContainerImpl;
import org.gephi.io.importer.impl.NodeDraftImpl;
import org.gephi.io.processor.spi.ProcessorConfigurationException;
import org.gephi.project.api.Workspace;
import org.gephi.project.api.WorkspaceMetaData;
import org.gephi.project.impl.WorkspaceImpl;
import org.junit.Assert;
import org.junit.Test;

public class DefaultProcessorTest {

    @Test
    public void testProcess() {
        ImportContainerImpl importContainer = new ImportContainerImpl();
        NodeDraft nodeDraft = new NodeDraftImpl(importContainer, "1", 1);
        importContainer.addNode(nodeDraft);

        Workspace workspace = new WorkspaceImpl(null, 1);
        DefaultProcessor defaultProcessor = new DefaultProcessor();
        defaultProcessor.setContainers(new ImportContainerImpl[] {importContainer});
        defaultProcessor.setWorkspace(workspace);
        defaultProcessor.process();

        GraphModel graphModel = workspace.getLookup().lookup(GraphModel.class);
        Node node = graphModel.getGraph().getNode("1");
        Assert.assertNotNull(node);
    }

    @Test
    public void testMeta() {
        ImportContainerImpl importContainer = new ImportContainerImpl();
        importContainer.setMetadata(MetadataDraft.builder().description("foo").title("bar").build());

        Workspace workspace = new WorkspaceImpl(null, 1);
        DefaultProcessor defaultProcessor = new DefaultProcessor();
        defaultProcessor.setContainers(new ImportContainerImpl[] {importContainer});
        defaultProcessor.setWorkspace(workspace);
        defaultProcessor.process();

        WorkspaceMetaData workspaceMetaData = workspace.getWorkspaceMetadata();
        Assert.assertEquals("foo", workspaceMetaData.getDescription());
        Assert.assertEquals("bar", workspaceMetaData.getTitle());
    }

    @Test
    public void testSourceSetsSourceAndRenamesSuppliedWorkspace() {
        ImportContainerImpl importContainer = new ImportContainerImpl();
        importContainer.addNode(new NodeDraftImpl(importContainer, "1", 1));
        importContainer.setSource("some-file.gexf");

        Workspace workspace = new WorkspaceImpl(null, 1);
        DefaultProcessor defaultProcessor = new DefaultProcessor();
        defaultProcessor.setContainers(new ImportContainerImpl[] {importContainer});
        defaultProcessor.setWorkspace(workspace);
        defaultProcessor.process();

        Assert.assertEquals("some-file.gexf", workspace.getSource());
        Assert.assertEquals("some-file", workspace.getName());
    }

    @Test(expected = ProcessorConfigurationException.class)
    public void testConfigurationMismatchThrows() {
        // Workspace will be initialized with default INTERVAL time representation
        Workspace workspace = new WorkspaceImpl(null, 1);

        // Container uses TIMESTAMP → incompatible with workspace's INTERVAL config
        ImportContainerImpl importContainer = new ImportContainerImpl();
        importContainer.setElementIdType(ElementIdType.INTEGER);

        DefaultProcessor processor = new DefaultProcessor();
        processor.setContainers(new ImportContainerImpl[] {importContainer});
        processor.setWorkspace(workspace);
        processor.process();
    }

    @Test
    public void testConfigurationMismatchLogsIssue() {
        Workspace workspace = new WorkspaceImpl(null, 1);

        ImportContainerImpl importContainer = new ImportContainerImpl();
        importContainer.setElementIdType(ElementIdType.INTEGER);

        DefaultProcessor processor = new DefaultProcessor();
        processor.setContainers(new ImportContainerImpl[] {importContainer});
        processor.setWorkspace(workspace);

        try {
            processor.process();
            Assert.fail("Expected ProcessorConfigurationException");
        } catch (ProcessorConfigurationException e) {
            // expected
        }

        Report report = processor.getReport();
        Assert.assertNotNull(report);
        boolean hasSevereIssue = report.getIssuesList(Integer.MAX_VALUE).stream()
            .anyMatch(issue -> issue.getLevel() == Issue.Level.SEVERE);
        Assert.assertTrue("Report should contain a SEVERE issue for configuration mismatch", hasSevereIssue);
    }

    // A directed edge list with the rows a,b,1 / b,a,2 / b,a,4, imported with the graph type forced to undirected

    @Test
    public void testForcedUndirectedFirstKeepsFirstRowWeight() {
        Graph graph = importRows(EdgeMergeStrategy.FIRST, "ab ba ba", 1, 2, 4);
        Assert.assertEquals(1, graph.getEdgeCount());
        Assert.assertEquals(1.0, graph.getEdges().toArray()[0].getWeight(), 0.0);
    }

    @Test
    public void testForcedUndirectedLastKeepsLastRowWeight() {
        Graph graph = importRows(EdgeMergeStrategy.LAST, "ab ba ba", 1, 2, 4);
        Assert.assertEquals(1, graph.getEdgeCount());
        Assert.assertEquals(4.0, graph.getEdges().toArray()[0].getWeight(), 0.0);
    }

    @Test
    public void testForcedUndirectedAverageIsTheMeanOfAllRows() {
        Graph graph = importRows(EdgeMergeStrategy.AVG, "ab ba ba", 1, 2, 4);
        Assert.assertEquals(1, graph.getEdgeCount());
        Assert.assertEquals(7.0 / 3.0, graph.getEdges().toArray()[0].getWeight(), 1e-9);
    }

    @Test
    public void testForcedUndirectedSumMinMax() {
        Assert.assertEquals(7.0, importRows(EdgeMergeStrategy.SUM, "ab ba ba", 1, 2, 4).getEdges().toArray()[0]
            .getWeight(), 0.0);
        Assert.assertEquals(1.0, importRows(EdgeMergeStrategy.MIN, "ab ba ba", 1, 2, 4).getEdges().toArray()[0]
            .getWeight(), 0.0);
        Assert.assertEquals(4.0, importRows(EdgeMergeStrategy.MAX, "ab ba ba", 1, 2, 4).getEdges().toArray()[0]
            .getWeight(), 0.0);
    }

    @Test
    public void testForcedUndirectedNoMergeEdgeCountIgnoresRowOrder() {
        int first = importRows(EdgeMergeStrategy.NO_MERGE, "ab ba ba", 1, 2, 4).getEdgeCount();
        int second = importRows(EdgeMergeStrategy.NO_MERGE, "ba ab ba", 2, 1, 4).getEdgeCount();
        Assert.assertEquals("the number of edges depends on the order of the rows", first, second);
    }

    /**
     * Imports rows "ab" (a to b) or "ba" with the given weights into a new workspace. The rows are directed, as the
     * spreadsheet importer adds them; the graph type is then forced to undirected with the given merge strategy, in
     * the order ImportControllerImpl.process() applies them.
     */
    private static Graph importRows(EdgeMergeStrategy strategy, String rows, double... weights) {
        ImportContainerImpl container = new ImportContainerImpl();
        NodeDraftImpl a = container.factory().newNodeDraft("a");
        NodeDraftImpl b = container.factory().newNodeDraft("b");
        container.addNode(a);
        container.addNode(b);
        String[] directions = rows.split(" ");
        for (int i = 0; i < directions.length; i++) {
            EdgeDraftImpl edge = container.factory().newEdgeDraft("e" + i);
            boolean ab = directions[i].equals("ab");
            edge.setSource(ab ? a : b);
            edge.setTarget(ab ? b : a);
            edge.setDirection(EdgeDirection.DIRECTED);
            edge.setWeight(weights[i]);
            container.addEdge(edge);
        }
        container.verify();
        container.setEdgeDefault(EdgeDirectionDefault.UNDIRECTED);
        container.setEdgesMergeStrategy(strategy);
        container.closeLoader();

        Workspace workspace = new WorkspaceImpl(null, 1);
        DefaultProcessor processor = new DefaultProcessor();
        processor.setContainers(new ImportContainerImpl[] {container});
        processor.setWorkspace(workspace);
        processor.process();
        return workspace.getLookup().lookup(GraphModel.class).getGraph();
    }
}
