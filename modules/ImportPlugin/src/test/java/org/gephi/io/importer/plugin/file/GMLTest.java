package org.gephi.io.importer.plugin.file;

import java.io.StringReader;
import org.gephi.io.importer.api.Container;
import org.gephi.io.importer.api.Issue;
import org.gephi.io.importer.api.NodeDraft;
import org.gephi.io.importer.impl.ImportContainerImpl;
import org.junit.Assert;
import org.junit.Test;

public class GMLTest {

    @Test
    public void testLabels() {
        ImporterGML importer = new ImporterGML();
        importer.setReader(Utils.getReader("label.gml"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        Assert.assertTrue(container.verify());

        NodeDraft[] nodes = Utils.toNodesArray(container);

        Utils.assertSameIds(nodes, "A", "B", "C");
    }

    @Test
    public void testEmojis() {
        ImporterGML importer = new ImporterGML();
        importer.setReader(Utils.getReader("emojis.gml"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        Assert.assertTrue(container.verify());

        NodeDraft[] nodes = Utils.toNodesArray(container);
        NodeDraft node1 = nodes[0];

        Assert.assertEquals("✅", node1.getLabel());
    }

    @Test
    public void testCharacterEntities() {
        assertLabel("a\"b", "a&quot;b");
        assertLabel("Müller", "M&#252;ller");
        assertLabel("Müller", "M&#xFC;ller");
        assertLabel("✅", "&#9989;");
        assertLabel("&quot;", "&amp;quot;");
        assertLabel("AT&T; <$1>", "AT&T; &lt;$1&gt;");
        assertLabel("&#9999999;", "&#9999999;");
    }

    private void assertLabel(String expected, String gmlLabel) {
        ImporterGML importer = new ImporterGML();
        importer.setReader(new StringReader("graph [ node [ id 1 label \"" + gmlLabel + "\" ] ]"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        Assert.assertEquals(expected, Utils.toNodesArray(container)[0].getLabel());
    }

    @Test
    public void testInvalidNumericPropertyKey() {
        ImporterGML importer = new ImporterGML();
        importer.setReader(new StringReader("graph [ node [ 1.0 value ] ]"));

        Container container = new ImportContainerImpl();
        importer.execute(container.getLoader());

        Assert.assertTrue(importer.getReport().getIssuesList(100).stream()
            .anyMatch(issue -> issue.getLevel() == Issue.Level.SEVERE));
    }
}
