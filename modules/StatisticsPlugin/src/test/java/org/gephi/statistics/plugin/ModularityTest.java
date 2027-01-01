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

package org.gephi.statistics.plugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Random;
import junit.framework.TestCase;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.GraphModel;
import org.gephi.graph.api.Node;
import org.gephi.graph.api.UndirectedGraph;
import org.junit.Assert;
import org.junit.Test;

/**
 * @author Anna
 */
public class ModularityTest extends TestCase {

    @Test
    public void testTwoConnectedNodesModularity() {
        GraphModel graphModel = GraphGenerator.generateCompleteUndirectedGraph(2);
        UndirectedGraph graph = graphModel.getUndirectedGraph();

        Modularity mod = new Modularity();

        Modularity.CommunityStructure theStructure = mod.new CommunityStructure(graph);
        int[] comStructure = new int[graph.getNodeCount()];

        HashMap<String, Double> modularityValues = mod.computeModularity(graph, theStructure, comStructure,
            1., true, false);

        double modValue = modularityValues.get("modularity");
        int class1 = comStructure[0];
        int class2 = comStructure[1];

        assertEquals(modValue, 0.0);
        assertEquals(class1, class2);
    }

    @Test
    public void testGraphWithouLinksModularity() {
        GraphModel graphModel = GraphGenerator.generateNullUndirectedGraph(5);
        UndirectedGraph graph = graphModel.getUndirectedGraph();

        Modularity mod = new Modularity();

        Modularity.CommunityStructure theStructure = mod.new CommunityStructure(graph);
        int[] comStructure = new int[graph.getNodeCount()];

        HashMap<String, Double> modularityValues = mod.computeModularity(graph, theStructure, comStructure,
            1., true, false);

        double modValue = modularityValues.get("modularity");

        assertEquals(modValue, Double.NaN);
    }

    @Test
    public void testComputeBarbellGraphModularityNormalResolution() {
        GraphModel graphModel = GraphGenerator.generateCompleteUndirectedGraph(4);
        UndirectedGraph undirectedGraph = graphModel.getUndirectedGraph();
        Node[] nodes = new Node[4];
        for (int i = 0; i < 4; i++) {
            Node currentNode = graphModel.factory().newNode(((Integer) (i + 4)).toString());
            nodes[i] = currentNode;
            undirectedGraph.addNode(currentNode);
        }
        for (int i = 0; i < 3; i++) {
            for (int j = i + 1; j < 4; j++) {
                Edge currentEdge = graphModel.factory().newEdge(nodes[i], nodes[j], false);
                undirectedGraph.addEdge(currentEdge);
            }
        }
        Edge currentEdge =
            graphModel.factory().newEdge(undirectedGraph.getNode("0"), undirectedGraph.getNode("5"), false);
        undirectedGraph.addEdge(currentEdge);
        UndirectedGraph graph = graphModel.getUndirectedGraph();

        Modularity mod = new Modularity();

        Modularity.CommunityStructure theStructure = mod.new CommunityStructure(graph);
        int[] comStructure = new int[graph.getNodeCount()];

        HashMap<String, Double> modularityValues = mod.computeModularity(graph, theStructure, comStructure,
            1., true, false);

        double modValue = modularityValues.get("modularity");

        int class4 = comStructure[0];
        int class5 = comStructure[5];

        boolean correctResult = (class4 != class5 || modValue == 0.);

        assertTrue(correctResult);
    }

    @Test
    public void testComputeBarbellGraphHighResolution() {
        GraphModel graphModel = GraphGenerator.generateCompleteUndirectedGraph(4);
        UndirectedGraph undirectedGraph = graphModel.getUndirectedGraph();
        Node[] nodes = new Node[4];
        for (int i = 0; i < 4; i++) {
            Node currentNode = graphModel.factory().newNode(((Integer) (i + 4)).toString());
            nodes[i] = currentNode;
            undirectedGraph.addNode(currentNode);
        }
        for (int i = 0; i < 3; i++) {
            for (int j = i + 1; j < 4; j++) {
                Edge currentEdge = graphModel.factory().newEdge(nodes[i], nodes[j], false);
                undirectedGraph.addEdge(currentEdge);
            }
        }
        Edge currentEdge =
            graphModel.factory().newEdge(undirectedGraph.getNode("0"), undirectedGraph.getNode("5"), false);
        undirectedGraph.addEdge(currentEdge);
        UndirectedGraph graph = graphModel.getUndirectedGraph();

        Modularity mod = new Modularity();

        Modularity.CommunityStructure theStructure = mod.new CommunityStructure(graph);
        int[] comStructure = new int[graph.getNodeCount()];

        HashMap<String, Double> modularityValues = mod.computeModularity(graph, theStructure, comStructure,
            100., true, false);

        double modValue = modularityValues.get("modularity");

        int class4 = comStructure[0];
        int class5 = comStructure[5];

        assertEquals(modValue, 0.0);
        assertEquals(class4, class5);
    }

    @Test
    public void testComputeBarbellGraphModularityHasHighWeight() {
        GraphModel graphModel = GraphGenerator.generateCompleteUndirectedGraph(4);
        UndirectedGraph undirectedGraph = graphModel.getUndirectedGraph();
        Node[] nodes = new Node[4];
        for (int i = 0; i < 4; i++) {
            Node currentNode = graphModel.factory().newNode(((Integer) (i + 4)).toString());
            nodes[i] = currentNode;
            undirectedGraph.addNode(currentNode);
        }
        for (int i = 0; i < 3; i++) {
            for (int j = i + 1; j < 4; j++) {
                Edge currentEdge = graphModel.factory().newEdge(nodes[i], nodes[j], false);
                undirectedGraph.addEdge(currentEdge);
            }
        }
        Edge currentEdge =
            graphModel.factory().newEdge(undirectedGraph.getNode("0"), undirectedGraph.getNode("5"), 0, 100.f, false);
        undirectedGraph.addEdge(currentEdge);
        UndirectedGraph graph = graphModel.getUndirectedGraph();

        Modularity mod = new Modularity();

        Modularity.CommunityStructure theStructure = mod.new CommunityStructure(graph);
        int[] comStructure = new int[graph.getNodeCount()];

        HashMap<String, Double> modularityValues = mod.computeModularity(graph, theStructure, comStructure,
            1., true, true);

        int class4 = comStructure[0];
        int class5 = comStructure[5];

        assertEquals(class4, class5);
    }

    @Test
    public void testCyclicWithWeightsGraphModularity() {
        GraphModel graphModel = GraphModel.Factory.newInstance();
        UndirectedGraph undirectedGraph = graphModel.getUndirectedGraph();

        Node node1 = graphModel.factory().newNode("0");
        Node node2 = graphModel.factory().newNode("1");
        Node node3 = graphModel.factory().newNode("2");
        Node node4 = graphModel.factory().newNode("3");
        Node node5 = graphModel.factory().newNode("4");
        Node node6 = graphModel.factory().newNode("5");
        Node node7 = graphModel.factory().newNode("6");
        Node node8 = graphModel.factory().newNode("7");

        undirectedGraph.addNode(node1);
        undirectedGraph.addNode(node2);
        undirectedGraph.addNode(node3);
        undirectedGraph.addNode(node4);
        undirectedGraph.addNode(node5);
        undirectedGraph.addNode(node6);
        undirectedGraph.addNode(node7);
        undirectedGraph.addNode(node8);

        //Test 3 parallel edges summing weight = 10
        //Related issues ==> #1419 Getting null pointer error when trying to calculate modularity; #1526 NullPointerException on Modularity Statistics with gexf with kind / parallel nodes
        Edge edge12_1 = graphModel.factory().newEdge(node1, node2, 1, 2.f, false);
        Edge edge12_2 = graphModel.factory().newEdge(node1, node2, 2, 5.f, false);
        Edge edge12_3 = graphModel.factory().newEdge(node1, node2, 2, 3.f, false);

        Edge edge23 = graphModel.factory().newEdge(node2, node3, false);
        Edge edge34 = graphModel.factory().newEdge(node3, node4, 0, 10.f, false);
        Edge edge45 = graphModel.factory().newEdge(node4, node5, false);
        Edge edge56 = graphModel.factory().newEdge(node5, node6, 0, 10.f, false);
        Edge edge67 = graphModel.factory().newEdge(node6, node7, false);

        //Test 2 parallel edges summing weight = 10
        Edge edge78_1 = graphModel.factory().newEdge(node7, node8, 0, 5.f, false);
        Edge edge78_2 = graphModel.factory().newEdge(node7, node8, 0, 5.f, false);
        Edge edge81 = graphModel.factory().newEdge(node8, node1, false);

        undirectedGraph.addEdge(edge12_1);
        undirectedGraph.addEdge(edge12_2);
        undirectedGraph.addEdge(edge12_3);
        undirectedGraph.addEdge(edge23);
        undirectedGraph.addEdge(edge34);
        undirectedGraph.addEdge(edge45);
        undirectedGraph.addEdge(edge56);
        undirectedGraph.addEdge(edge67);
        undirectedGraph.addEdge(edge78_1);
        undirectedGraph.addEdge(edge78_2);
        undirectedGraph.addEdge(edge81);

        UndirectedGraph graph = graphModel.getUndirectedGraph();
        Modularity mod = new Modularity();

        Modularity.CommunityStructure theStructure = mod.new CommunityStructure(graph);
        int[] comStructure = new int[graph.getNodeCount()];

        HashMap<String, Double> modularityValues = mod.computeModularity(graph, theStructure, comStructure,
            1., true, true);

        int class1 = comStructure[0];
        int class2 = comStructure[1];
        int class4 = comStructure[3];
        int class5 = comStructure[4];
        int class7 = comStructure[6];
        int class8 = comStructure[7];

        assertEquals(class1, class2);
        assertEquals(class7, class8);
        Assert.assertNotEquals(class4, class5);
    }

    @Test
    public void testColumnCreation() {
        GraphModel graphModel = GraphGenerator.generateNullUndirectedGraph(1);

        Modularity h = new Modularity();
        h.execute(graphModel);

        Assert.assertTrue(graphModel.getNodeTable().hasColumn(Modularity.MODULARITY_CLASS));
    }

    @Test
    public void testColumnReplace() {
        GraphModel graphModel = GraphGenerator.generateNullUndirectedGraph(1);

        graphModel.getNodeTable().addColumn(Modularity.MODULARITY_CLASS, String.class);

        Modularity h = new Modularity();
        h.execute(graphModel);
    }

    @Test
    public void testCancelModularity() {
        GraphModel graphModel = GraphGenerator.generateCompleteUndirectedGraph(10);
        UndirectedGraph graph = graphModel.getUndirectedGraph();

        Modularity mod = new Modularity();
        mod.setProgressTicket(new CallbackProgressTicket(mod::cancel));

        mod.execute(graph);

        assertEquals(0.0, mod.getModularity(), 0.0);
    }

    @Test
    public void testCancelIsNotResetByComputeModularity() {
        GraphModel graphModel = GraphGenerator.generateCompleteUndirectedGraph(10);
        UndirectedGraph graph = graphModel.getUndirectedGraph();

        Modularity mod = new Modularity();
        Modularity.CommunityStructure theStructure = mod.new CommunityStructure(graph);
        int[] comStructure = new int[graph.getNodeCount()];

        mod.cancel();
        HashMap<String, Double> modularityValues = mod.computeModularity(graph, theStructure, comStructure,
            1., true, false);

        assertTrue(modularityValues.isEmpty());
    }

    /**
     * Regression test for #1630: modularity must terminate. On this five-node graph a node can be
     * tied between its own community and a neighbouring one; when ties were allowed to move a node,
     * about 2% of node orders swapped nodes back and forth forever. Every order must now finish.
     */
    @Test
    public void testModularityTerminatesWhenCommunitiesTie() throws InterruptedException {
        int[][] edges = {{0, 1}, {0, 2}, {0, 3}, {2, 4}, {1, 4}, {3, 4}, {2, 3}};
        for (int order = 0; order < 1000; order++) {
            GraphModel graphModel = GraphModel.Factory.newInstance();
            UndirectedGraph graph = graphModel.getUndirectedGraph();
            List<Integer> nodeOrder = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                nodeOrder.add(i);
            }
            Collections.shuffle(nodeOrder, new Random(order));
            Node[] nodes = new Node[5];
            for (int i : nodeOrder) {
                nodes[i] = graphModel.factory().newNode(String.valueOf(i));
                graph.addNode(nodes[i]);
            }
            for (int[] e : edges) {
                graph.addEdge(graphModel.factory().newEdge(nodes[e[0]], nodes[e[1]], false));
            }

            Modularity mod = new Modularity();
            Thread run = new Thread(() -> mod.execute(graph));
            run.setDaemon(true);
            run.start();
            run.join(10_000);
            if (run.isAlive()) {
                mod.cancel();
                fail("Modularity did not terminate for node order " + order);
            }
        }
    }

    /**
     * Regression test for #1630: after the first level, a node with a self-loop stayed linked to the
     * communities it had left and moved back and forth between two empty ones forever. The weights
     * leave no ties, so this happens whatever the community order. Edge 18-19 only adds total weight.
     */
    @Test
    public void testModularityTerminatesWithSelfLoopsAfterFirstLevel() throws InterruptedException {
        int[][] edges = {{0, 3, 100}, {1, 5, 125}, {1, 12, 121}, {2, 13, 100}, {2, 7, 130}, {3, 14, 100},
            {4, 2, 100}, {5, 10, 100}, {5, 0, 130}, {6, 3, 130}, {6, 16, 100}, {7, 4, 100}, {8, 0, 100},
            {9, 17, 100}, {9, 12, 100}, {10, 8, 100}, {10, 16, 120}, {11, 9, 120}, {11, 15, 130},
            {12, 10, 125}, {13, 7, 100}, {13, 17, 100}, {14, 5, 100}, {14, 8, 130}, {15, 7, 100},
            {15, 4, 100}, {16, 1, 100}, {16, 14, 100}, {17, 7, 100}, {17, 11, 100}, {18, 19, 10000}};
        GraphModel graphModel = GraphModel.Factory.newInstance();
        UndirectedGraph graph = graphModel.getUndirectedGraph();
        Node[] nodes = new Node[20];
        for (int i = 0; i < nodes.length; i++) {
            nodes[i] = graphModel.factory().newNode(String.valueOf(i));
            graph.addNode(nodes[i]);
        }
        for (int[] e : edges) {
            graph.addEdge(graphModel.factory().newEdge(nodes[e[0]], nodes[e[1]], 0, e[2], false));
        }

        Modularity mod = new Modularity();
        Thread run = new Thread(() -> mod.execute(graph));
        run.setDaemon(true);
        run.start();
        run.join(10_000);
        if (run.isAlive()) {
            mod.cancel();
            fail("Modularity did not terminate");
        }
    }

    /**
     * Regression test for #3322: each first-level community must start with the weight of its node.
     */
    @Test
    public void testFirstLevelCommunitiesStartWithTheirNodeWeight() {
        GraphModel graphModel = GraphGenerator.generateCompleteUndirectedGraph(4);
        Modularity mod = new Modularity();

        Modularity.CommunityStructure theStructure = mod.new CommunityStructure(graphModel.getUndirectedGraph());

        for (int i = 0; i < theStructure.N; i++) {
            assertEquals(3.0, theStructure.nodeCommunities[i].weightSum, 0.0);
        }
    }

    @Test
    public void testSelfLoopDoesNotChangeUnweightedModularity() {
        GraphModel graphModel = GraphGenerator.generateNullUndirectedGraph(6);
        UndirectedGraph graph = graphModel.getUndirectedGraph();
        Node[] nodes = graph.getNodes().toArray();
        int[][] edges = {{0, 1}, {1, 2}, {0, 2}, {3, 4}, {4, 5}, {3, 5}, {2, 3}, {0, 0}};
        for (int[] edge : edges) {
            graph.addEdge(graphModel.factory().newEdge(nodes[edge[0]], nodes[edge[1]], false));
        }

        // Ignoring the self-loop leaves two triangles with six internal edges and equal degrees.
        for (boolean weighted : new boolean[] {true, false}) {
            Modularity mod = new Modularity();
            mod.setUseWeight(weighted);
            mod.execute(graph);
            assertEquals(6.0 / 7 - 0.5, mod.getModularity(), 1e-9);
        }
    }

    /**
     * The first level groups {0, 2}, {1, 4} and {3, 5}. On the next one {0, 2} joins {3, 5}, and {3, 5}
     * must then leave for {1, 4}. Counting its self-loop (edge 3-5) as a link to {0, 2} kept it there.
     */
    @Test
    public void testSelfLoopDoesNotCountAsLinkToOwnCommunity() {
        int[][] edges = {{0, 2, 2}, {0, 3, 7}, {1, 3, 3}, {1, 4, 1}, {3, 4, 1}, {3, 5, 9}};
        GraphModel graphModel = GraphModel.Factory.newInstance();
        UndirectedGraph graph = graphModel.getUndirectedGraph();
        Node[] nodes = new Node[6];
        for (int i = 0; i < nodes.length; i++) {
            nodes[i] = graphModel.factory().newNode(String.valueOf(i));
            graph.addNode(nodes[i]);
        }
        for (int[] e : edges) {
            graph.addEdge(graphModel.factory().newEdge(nodes[e[0]], nodes[e[1]], 0, e[2], false));
        }

        Modularity mod = new Modularity();
        mod.execute(graph);

        Object community = nodes[3].getAttribute(Modularity.MODULARITY_CLASS);
        assertEquals(community, nodes[1].getAttribute(Modularity.MODULARITY_CLASS));
        Assert.assertNotEquals(community, nodes[0].getAttribute(Modularity.MODULARITY_CLASS));
    }
}
