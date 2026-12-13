/*
 Copyright 2008-2026 Gephi
 Website : http://www.gephi.org

 This file is part of Gephi.

 DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS HEADER.

 Copyright 2026 Gephi Consortium. All rights reserved.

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

 Portions Copyrighted 2026 Gephi Consortium.
 */

package org.gephi.filters.plugin.attribute;

import org.gephi.filters.api.Range;
import org.gephi.graph.GraphGenerator;
import org.gephi.graph.api.Column;
import org.gephi.graph.api.Graph;
import org.gephi.graph.api.Node;
import org.junit.Assert;
import org.junit.Test;

public class AttributeRangeBuilderTest {

    @Test
    public void testNegativeZeroIsInRangeStartingAtZero() {
        Graph graph = GraphGenerator.build().generateTinyGraph().getGraph();
        Column column = graph.getModel().getNodeTable().addColumn("score", Double.class);
        Node zero = graph.getNode(GraphGenerator.FIRST_NODE);
        Node two = graph.getNode(GraphGenerator.SECOND_NODE);
        zero.setAttribute(column, -0.0);
        two.setAttribute(column, 2.0);

        AttributeRangeBuilder.AttributeRangeFilter.Node filter = new AttributeRangeBuilder.AttributeRangeFilter.Node(column);
        filter.setRange(new Range(0.0, 1.0));

        Assert.assertTrue(filter.evaluate(graph, zero));
        Assert.assertFalse(filter.evaluate(graph, two));
    }

    @Test
    public void testSignedZerosAreInRangesBoundedByTheOtherZero() {
        Assert.assertTrue(new Range(0.0, 1.0).isInRange(-0.0));
        Assert.assertTrue(new Range(-1.0, -0.0).isInRange(0.0));
        Assert.assertTrue(new Range(0f, 1f).isInRange(-0f));
        Assert.assertTrue(new Range(-1f, -0f).isInRange(0f));
        Assert.assertFalse(new Range(0.0, 1.0, false, true).isInRange(-0.0));
        Assert.assertFalse(new Range(-1.0, -0.0, true, false).isInRange(0.0));
    }

    @Test
    public void testNaNIsNotInANumericRange() {
        Assert.assertFalse(new Range(0.0, 1.0).isInRange(Double.NaN));
        Assert.assertFalse(new Range(0f, 1f).isInRange(Float.NaN));
    }
}
