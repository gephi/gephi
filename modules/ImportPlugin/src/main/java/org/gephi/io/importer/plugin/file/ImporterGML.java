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

package org.gephi.io.importer.plugin.file;

import java.awt.Color;
import java.io.IOException;
import java.io.LineNumberReader;
import java.io.Reader;
import java.util.ArrayList;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.gephi.io.importer.api.ContainerLoader;
import org.gephi.io.importer.api.EdgeDirection;
import org.gephi.io.importer.api.EdgeDirectionDefault;
import org.gephi.io.importer.api.EdgeDraft;
import org.gephi.io.importer.api.ImportUtils;
import org.gephi.io.importer.api.Issue;
import org.gephi.io.importer.api.NodeDraft;
import org.gephi.io.importer.api.Report;
import org.gephi.io.importer.spi.FileImporter;
import org.gephi.utils.longtask.spi.LongTask;
import org.gephi.utils.progress.Progress;
import org.gephi.utils.progress.ProgressTicket;
import org.openide.util.NbBundle;

//Inspired from infovis.graph.io;
//Original author Jean-Daniel Fekete
public class ImporterGML implements FileImporter, LongTask {

    //Character entities, the way GML writes quotes, ampersands and non-ASCII characters in strings
    private static final Pattern ENTITY =
        Pattern.compile("&(?:#(\\d{1,7})|#[xX](\\p{XDigit}{1,6})|(quot|amp|lt|gt|apos));");

    //Architecture
    private Reader reader;
    private ContainerLoader container;
    private Report report;
    private ProgressTicket progressTicket;
    private boolean cancel = false;

    @Override
    public boolean execute(ContainerLoader container) {
        this.container = container;
        this.report = new Report();
        LineNumberReader lineReader = ImportUtils.getTextReader(reader);
        try {
            importData(lineReader);
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            try {
                lineReader.close();
            } catch (IOException ex) {
            }
        }
        return !cancel;
    }

    private void importData(LineNumberReader reader) throws Exception {
        Progress.start(progressTicket);

        ArrayList<Object> list;
        list = parseList(reader);

        boolean ret = false;
        for (int i = 0; i < list.size(); i++) {
            if ("graph".equals(list.get(i)) && list.size() >= i + 2 && list.get(i + 1) instanceof ArrayList) {
                ret = parseGraph((ArrayList) list.get(i + 1));
            }
        }
        if (!ret) {
            report.logIssue(
                new Issue(NbBundle.getMessage(ImporterGML.class, "importerGML_error_badparsing"), Issue.Level.SEVERE));
        }

        Progress.finish(progressTicket);
    }

    private ArrayList<Object> parseList(LineNumberReader reader) throws IOException {

        ArrayList<Object> list = new ArrayList<>();
        char t = ' ';
        boolean readString = false;
        String stringBuffer = "";

        while (reader.ready() && (t != ((char) -1))) {
            t = (char) reader.read();
            if (readString) {
                if (t == '"') {
                    list.add(decodeEntities(stringBuffer));
                    stringBuffer = "";
                    readString = false;
                } else {
                    stringBuffer += t;
                }
            } else {
                switch (t) {
                    case '[':
                        list.add(parseList(reader));
                        break;
                    case ']':
                        return list;
                    case '"':
                        readString = true;
                        break;
                    case ' ':
                    case '\t':
                    case '\n':
                        if (!stringBuffer.isEmpty()) {
                            //First try to parse as long, if not possible, try double.
                            try {
                                Long longValue = Long.valueOf(stringBuffer);
                                list.add(longValue);
                            } catch (NumberFormatException e1) {
                                try {
                                    Double doubleValue = Double.valueOf(stringBuffer);
                                    list.add(doubleValue);
                                } catch (NumberFormatException e2) {
                                    list.add(stringBuffer);
                                }
                            }
                            stringBuffer = "";
                        }
                        break;
                    default:
                        stringBuffer += t;
                        break;
                }
            }
        }
        return list;
    }

    private static String decodeEntities(String str) {
        return ENTITY.matcher(str).replaceAll(match -> Matcher.quoteReplacement(decodeEntity(match)));
    }

    private static String decodeEntity(MatchResult entity) {
        if (entity.group(3) != null) {
            switch (entity.group(3)) {
                case "quot":
                    return "\"";
                case "amp":
                    return "&";
                case "lt":
                    return "<";
                case "gt":
                    return ">";
                default:
                    return "'";
            }
        }
        int codePoint = entity.group(1) != null ? Integer.parseInt(entity.group(1)) :
            Integer.parseInt(entity.group(2), 16);
        return Character.isValidCodePoint(codePoint) ? Character.toString(codePoint) : entity.group();
    }

    private boolean parseGraph(ArrayList list) {
        if (!isValidPropertyList(list)) {
            return false;
        }
        Progress.switchToDeterminate(progressTicket, list.size());

        boolean ret = true;
        for (int i = 0; i < list.size(); i += 2) {
            Object key = list.get(i);
            Object value = list.get(i + 1);
            if ("node".equals(key)) {
                if (!(value instanceof ArrayList)) {
                    return false;
                }
                ret = parseNode((ArrayList) value);
            } else if ("edge".equals(key)) {
                if (!(value instanceof ArrayList)) {
                    return false;
                }
                ret = parseEdge((ArrayList) value);
            } else if ("directed".equals(key)) {
                if (value instanceof Number) {
                    EdgeDirectionDefault edgeDefault =
                        ((Number) value).intValue() == 1 ? EdgeDirectionDefault.DIRECTED :
                            EdgeDirectionDefault.UNDIRECTED;
                    container.setEdgeDefault(edgeDefault);
                } else {
                    report.logIssue(
                        new Issue(NbBundle.getMessage(ImporterGML.class, "importerGML_error_directedgraphparse"),
                            Issue.Level.WARNING));
                }
            } else {
            }
            if (!ret) {
                break;
            }
            if (cancel) {
                break;
            }
            Progress.progress(progressTicket);
        }
        return ret;
    }

    private boolean isValidPropertyList(ArrayList list) {
        if ((list.size() & 1) != 0) {
            return false;
        }
        for (int i = 0; i < list.size(); i += 2) {
            if (!(list.get(i) instanceof String)) {
                return false;
            }
            Object value = list.get(i + 1);
            if (value instanceof ArrayList && !isValidPropertyList((ArrayList) value)) {
                return false;
            }
        }
        return true;
    }

    private boolean parseNode(ArrayList list) {
        String id = null;
        String label = null;
        for (int i = 0; i < list.size(); i += 2) {
            String key = (String) list.get(i);
            Object value = list.get(i + 1);
            if ("id".equalsIgnoreCase(key)) {
                id = value.toString();
            } else if ("label".equalsIgnoreCase(key)) {
                label = value.toString();
            }
        }
        NodeDraft node;
        if (id != null) {
            node = container.factory().newNodeDraft(id);
        } else {
            node = container.factory().newNodeDraft();
        }
        if (label != null) {
            node.setLabel(label);
        }
        if (id == null) {
            report.logIssue(new Issue(NbBundle.getMessage(ImporterGML.class, "importerGML_error_nodeidmissing"),
                Issue.Level.WARNING));
        }
        boolean ret = addNodeAttributes(node, "", list);
        container.addNode(node);
        return ret;
    }

    private boolean addNodeAttributes(NodeDraft node, String prefix, ArrayList list) {
        boolean ret = true;
        for (int i = 0; i < list.size(); i += 2) {
            String key = (String) list.get(i);
            Object value = list.get(i + 1);
            if ("id".equalsIgnoreCase(key) || "label".equalsIgnoreCase(key)) {
                continue; // already parsed
            }
            if (value instanceof ArrayList) {
                // keep the  hierarchy
                ret = addNodeAttributes(node, prefix + "." + key, (ArrayList) value);
                if (!ret) {
                    break;
                }
            } else if ("x".equalsIgnoreCase(key) && value instanceof Number) {
                node.setX(((Number) value).floatValue());
            } else if ("y".equalsIgnoreCase(key) && value instanceof Number) {
                node.setY(((Number) value).floatValue());
            } else if ("z".equalsIgnoreCase(key) && value instanceof Number) {
                node.setZ(((Number) value).floatValue());
            } else if ("w".equalsIgnoreCase(key) && value instanceof Number) {
                node.setSize(((Number) value).floatValue());
            } else if ("h".equalsIgnoreCase(key)) {
            } else if ("d".equalsIgnoreCase(key)) {
            } else if ("fill".equalsIgnoreCase(key)) {
                if (value instanceof String) {
                    node.setColor((String) value);
                } else if (value instanceof Number) {
                    node.setColor(new Color(((Number) value).intValue()));
                }
            } else {
                node.setValue(key, value);
            }
        }
        return ret;
    }

    private boolean parseEdge(ArrayList list) {
        String id = null;
        for (int i = 0; i < list.size(); i += 2) {
            String key = (String) list.get(i);
            Object value = list.get(i + 1);
            if ("id".equalsIgnoreCase(key)) {
                id = value.toString();
            }
        }
        EdgeDraft edgeDraft;
        if (id != null) {
            edgeDraft = container.factory().newEdgeDraft(id);
        } else {
            edgeDraft = container.factory().newEdgeDraft();
        }

        for (int i = 0; i < list.size(); i += 2) {
            String key = (String) list.get(i);
            Object value = list.get(i + 1);
            if ("source".equals(key)) {
                NodeDraft source = container.getNode(value.toString());
                edgeDraft.setSource(source);
            } else if ("target".equals(key)) {
                NodeDraft target = container.getNode(value.toString());
                edgeDraft.setTarget(target);
            } else if ("value".equals(key) || "weight".equals(key)) {
                if (value instanceof Number) {
                    edgeDraft.setWeight(((Number) value).doubleValue());
                }
            } else if ("label".equals(key)) {
                edgeDraft.setLabel(value.toString());
            }
        }
        boolean ret = addEdgeAttributes(edgeDraft, "", list);
        container.addEdge(edgeDraft);
        return ret;
    }

    private boolean addEdgeAttributes(EdgeDraft edge, String prefix, ArrayList list) {
        boolean ret = true;
        for (int i = 0; i < list.size(); i += 2) {
            String key = (String) list.get(i);
            Object value = list.get(i + 1);
            if ("id".equalsIgnoreCase(key) || "source".equalsIgnoreCase(key) || "target".equalsIgnoreCase(key) ||
                "value".equalsIgnoreCase(key) || "weight".equalsIgnoreCase(key) || "label".equalsIgnoreCase(key)) {
                continue; // already parsed
            }
            if (value instanceof ArrayList) {
                // keep the hierarchy
                ret = addEdgeAttributes(edge, prefix + "." + key, (ArrayList) value);
                if (!ret) {
                    break;
                }
            } else if ("directed".equalsIgnoreCase(key)) {
                if (value instanceof Number) {
                    EdgeDirection type =
                        ((Number) value).intValue() == 1 ? EdgeDirection.DIRECTED : EdgeDirection.UNDIRECTED;
                    edge.setDirection(type);
                } else {
                    report.logIssue(new Issue(
                        NbBundle.getMessage(ImporterGML.class, "importerGML_error_directedparse", edge.toString()),
                        Issue.Level.WARNING));
                }
            } else if ("fill".equalsIgnoreCase(key)) {
                if (value instanceof String) {
                    edge.setColor((String) value);
                } else if (value instanceof Number) {
                    edge.setColor(new Color(((Number) value).intValue()));
                }
            } else {
                edge.setValue(key, value);
            }
        }
        return ret;
    }

    @Override
    public void setReader(Reader reader) {
        this.reader = reader;
    }

    @Override
    public ContainerLoader getContainer() {
        return container;
    }

    @Override
    public Report getReport() {
        return report;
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
}
