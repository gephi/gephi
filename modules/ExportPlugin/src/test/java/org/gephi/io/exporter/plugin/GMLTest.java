package org.gephi.io.exporter.plugin;

import java.io.IOException;
import org.gephi.graph.GraphGenerator;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.Node;
import org.junit.Assert;
import org.junit.Test;

public class GMLTest {

    @Test
    public void testQuotesAndAmpersands() throws IOException {
        GraphGenerator graphGenerator = GraphGenerator.build().generateTinyGraph().addStringNodeColumn();
        Node node = graphGenerator.getGraph().getNodes().toArray()[0];
        node.setLabel("a\"b & c");
        node.setAttribute(GraphGenerator.STRING_COLUMN, "5\" & 6\"\n7");
        Edge edge = graphGenerator.getGraph().getEdges().toArray()[0];
        edge.setLabel("\"x\"");

        ExporterGML exporter = new ExporterGML();
        exporter.setWorkspace(graphGenerator.getWorkspace());
        String gml = Utils.toString(exporter);

        Assert.assertTrue(gml, gml.contains("label \"a&quot;b &amp; c\""));
        Assert.assertTrue(gml, gml.contains("\"5&quot; &amp; 6&quot; 7\""));
        Assert.assertTrue(gml, gml.contains("label \"&quot;x&quot;\""));
    }
}
