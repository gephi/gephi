/*
 Copyright 2008-2011 Gephi
 Authors : Taras Klaskovsky <megaterik@gmail.com>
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

package org.gephi.io.exporter.plugin;

import java.awt.Color;
import java.io.IOException;
import java.io.Writer;
import org.gephi.graph.api.Column;
import org.gephi.graph.api.Edge;
import org.gephi.graph.api.EdgeIterable;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.GraphController;
import org.gephi.graph.api.GraphModel;
import org.gephi.graph.api.Node;
import org.gephi.graph.api.NodeIterable;
import org.gephi.io.exporter.spi.CharacterExporter;
import org.gephi.io.exporter.spi.GraphExporter;
import org.gephi.project.api.Workspace;
import org.gephi.utils.longtask.spi.LongTask;
import org.gephi.utils.progress.Progress;
import org.gephi.utils.progress.ProgressTicket;
import org.openide.util.Lookup;

/**
 * @author megaterik
 */
public class ExporterGML implements GraphExporter, CharacterExporter, LongTask {

    private NormalizationHelper normalization;
    private boolean exportVisible = false;
    private Workspace workspace;
    private GraphModel graphModel;
    private Writer writer;
    private ProgressTicket progressTicket;
    private boolean cancel = false;
    //options
    private int spaces = 2;
    private int currentSpaces = 0;
    private boolean exportLabel = true;
    private boolean exportCoordinates = true;
    private boolean exportNodeSize = true;
    private boolean exportEdgeSize = true;
    private final boolean exportDynamicWeight = true;
    private boolean exportColor = true;
    private boolean exportNotRecognizedElements = true;
    //data to normalize
    private boolean normalize = false;

    public boolean isNormalize() {
        return normalize;
    }

    public void setNormalize(boolean normalize) {
        this.normalize = normalize;
    }

    @Override
    public boolean isExportVisible() {
        return exportVisible;
    }

    @Override
    public void setExportVisible(boolean exportVisible) {
        this.exportVisible = exportVisible;
    }

    @Override
    public boolean execute() {
        GraphController graphController = Lookup.getDefault().lookup(GraphController.class);
        graphModel = graphController.getGraphModel(workspace);
        graphModel.getGraph().readLock();
        try {
            Graph graph = exportVisible ? graphModel.getGraphVisible() : graphModel.getGraph();

            Progress.start(progressTicket, graph.getNodeCount() + graph.getEdgeCount());

            normalization = NormalizationHelper.build(normalize, graph);
            exportData(graph);
        } catch (IOException e) {
            throw new RuntimeException(e);
        } finally {
            graphModel.getGraph().readUnlock();
            Progress.finish(progressTicket);
        }

        return !cancel;
    }

    private void printOpen(String s) throws IOException {
        for (int i = 0; i < currentSpaces; i++) {
            writer.write(' ');
        }
        writer.write(s + "\n");
        for (int i = 0; i < currentSpaces; i++) {
            writer.write(' ');
        }
        writer.write("[\n");

        currentSpaces += spaces;
    }

    private void printClose() throws IOException {
        currentSpaces -= spaces;

        for (int i = 0; i < currentSpaces; i++) {
            writer.write(' ');
        }
        writer.write("]\n");

    }

    private void printTag(String s) throws IOException {
        for (int i = 0; i < currentSpaces; i++) {
            writer.write(' ');
        }
        writer.write(s + "\n");
    }

    private void exportData(Graph graph) throws IOException {
        printOpen("graph");
        printTag("Creator \"Gephi\"");
        if (graph.isDirected() || graph.isMixed()) {
            printTag("directed 1");
        } else if (graph.isUndirected()) {
            printTag("directed 0");
        }
        NodeIterable nodeIterable = graph.getNodes();
        for (Node node : nodeIterable) {
            if (cancel) {
                nodeIterable.doBreak();
                return;
            }
            printNode(node, graph);
        }
        EdgeIterable edgeIterable = graph.getEdges();
        for (Edge edge : edgeIterable) {
            if (cancel) {
                edgeIterable.doBreak();
                return;
            }
            printEdge(edge, graph);
        }
        printClose();
    }

    private void printEdge(Edge edge, Graph graph) throws IOException {
        printOpen("edge");
        printTag("id " + edge.getId());
        printTag("source " + edge.getSource().getId());
        printTag("target " + edge.getTarget().getId());
        if (exportLabel && edge.getLabel() != null) {
            printTag("label \"" + escape(edge.getLabel()) + "\"");
        }
        if (exportEdgeSize) {
            if (exportDynamicWeight) {
                printTag("value " + edge.getWeight(graph.getView()));
            } else {
                printTag("value " + edge.getWeight());
            }
        }
        if (graph.isMixed()) { //if graph not mixed, then all edges have the same direction, described earlier
            if (edge.isDirected()) {
                printTag("directed 1");
            } else {
                printTag("directed 0");
            }
        }
        if (exportColor && edge.alpha() != 0f) {
            Color color = edge.getColor();
            printTag(
                "fill \"" + String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue()) + "\"");
        }

        if (exportNotRecognizedElements) {
            for (Column col : graphModel.getEdgeTable()) {
                if (!col.isProperty()) {
                    Object value = edge.getAttribute(col, graph.getView());
                    if (value != null) {
                        printTag(formatTitle(col.getTitle()) + " \"" + formatValue(value) + "\"");
                    }
                }
            }
        }

        printClose();
        Progress.progress(progressTicket);
    }

    private void printNode(Node node, Graph graph) throws IOException {
        printOpen("node");
        printTag("id " + node.getId());
        if (exportLabel && node.getLabel() != null) {
            printTag("label \"" + escape(node.getLabel()) + "\"");
        }
        if (exportCoordinates || exportNodeSize || exportColor) {
            printOpen("graphics");
            if (exportCoordinates) {
                printTag("x " + normalization.normalizeX(node.x()));
                printTag("y " + normalization.normalizeY(node.y()));
                printTag("z " + normalization.normalizeZ(node.z()));
            }
            if (exportNodeSize) {
                final float size = normalization.normalizeSize(node.size());
                printTag("w " + size);
                printTag("h " + size);
                printTag("d " + size);
            }
            if (exportColor) {
                Color color = node.getColor();
                printTag("fill \"" + String.format("#%02x%02x%02x", color.getRed(), color.getGreen(), color.getBlue()) +
                    "\"");
            }
            printClose();
        }
        if (exportNotRecognizedElements) {
            for (Column col : graphModel.getNodeTable()) {
                if (!col.isProperty()) {
                    Object value = node.getAttribute(col, graph.getView());
                    if (value != null) {
                        printTag(formatTitle(col.getTitle()) + " \"" + formatValue(value) + "\"");
                    }
                }
            }
        }
        printClose();
        Progress.progress(progressTicket);
    }

    @Override
    public Workspace getWorkspace() {
        return workspace;
    }

    @Override
    public void setWorkspace(Workspace workspace) {
        this.workspace = workspace;
    }

    @Override
    public void setWriter(Writer writer) {
        this.writer = writer;
    }

    @Override
    public boolean cancel() {
        cancel = true;
        return true;
    }

    @Override
    public void setProgressTicket(ProgressTicket progressTicket) {
        this.progressTicket = progressTicket;
    }

    public boolean isExportColor() {
        return exportColor;
    }

    public void setExportColor(boolean exportColor) {
        this.exportColor = exportColor;
    }

    public boolean isExportCoordinates() {
        return exportCoordinates;
    }

    public void setExportCoordinates(boolean exportCoordinates) {
        this.exportCoordinates = exportCoordinates;
    }

    public boolean isExportEdgeSize() {
        return exportEdgeSize;
    }

    public void setExportEdgeSize(boolean exportEdgeSize) {
        this.exportEdgeSize = exportEdgeSize;
    }

    public boolean isExportLabel() {
        return exportLabel;
    }

    public void setExportLabel(boolean exportLabel) {
        this.exportLabel = exportLabel;
    }

    public boolean isExportNodeSize() {
        return exportNodeSize;
    }

    public void setExportNodeSize(boolean exportNodeSize) {
        this.exportNodeSize = exportNodeSize;
    }

    public boolean isExportNotRecognizedElements() {
        return exportNotRecognizedElements;
    }

    public void setExportNotRecognizedElements(boolean exportNotRecognizedElements) {
        this.exportNotRecognizedElements = exportNotRecognizedElements;
    }

    public int getSpaces() {
        return spaces;
    }

    public void setSpaces(int spaces) {
        this.spaces = spaces;
    }

    /**
     * Returns string that can be normally read by import GML tokenizer. removes
     * '"[]# and space, adds "column" to beginning of string if starts with
     * digit.
     *
     * @param s input
     * @return formated title
     */
    private String formatTitle(String s) {
        String res =
            s.replace("\"", "").replace("'", "").replace("[", "").replace("]", "").replace(" ", "").replace("#", "");
        if (s.charAt(0) >= '0' && s.charAt(0) <= '9') {
            return ("column" + res);
        } else {
            return (res);
        }
    }

    private String formatValue(Object obj) {
        String res = obj.toString();
        return escape(res.replace("\r\n", " ").replace("\n", " "));//remove line feeds
    }

    /**
     * Writes ampersands and quotes as character entities, because a quote ends a GML string.
     */
    private String escape(String s) {
        return s.replace("&", "&amp;").replace("\"", "&quot;");
    }
}
