/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.sis.metadata.iso.identification;

import jakarta.xml.bind.JAXBException;
import org.opengis.metadata.identification.RepresentativeFraction;
import org.opengis.metadata.identification.Resolution;
import org.opengis.referencing.cs.CoordinateSystem;
import org.opengis.referencing.cs.AxisDirection;
import org.apache.sis.xml.Namespaces;
import org.apache.sis.xml.internal.shared.LegacyNamespaces;
import org.apache.sis.xml.bind.Context;
import static org.apache.sis.xml.bind.gml.MeasureTest.UOM_URL;

// Test dependencies
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.apache.sis.xml.test.TestCase;
import org.apache.sis.test.mock.CoordinateSystemMock;
import org.apache.sis.test.mock.CoordinateSystemAxisMock;

// Specific to the geoapi-4.0 branch:
import javax.measure.quantity.Length;
import org.apache.sis.measure.Units;
import org.apache.sis.measure.Quantities;


/**
 * Tests {@link DefaultResolution}.
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @author  Cullen Rombach (Image Matters)
 */
@SuppressWarnings("exports")
public final class DefaultResolutionTest extends TestCase.WithLogs {
    /**
     * Creates a new test case.
     */
    public DefaultResolutionTest() {
        super(Context.LOGGER);
    }

    /**
     * Tests the {@link DefaultResolution#DefaultResolution(RepresentativeFraction)} constructor.
     *
     * @see <a href="https://issues.apache.org/jira/browse/SIS-195">SIS-195</a>
     */
    @Test
    public void testConstructor() {
        final var scale = new DefaultRepresentativeFraction();
        scale.setDenominator(100);
        final var metadata = new DefaultResolution(scale);
        assertSame(scale, metadata.getEquivalentScale());
        loggings.assertNoUnexpectedLog();
    }

    /**
     * Tests the various setter methods. Since they are exclusive properties,
     * we expect any new property to replace the old one.
     */
    @Test
    public void testSetExclusiveProperties() {
        final var metadata = new DefaultResolution();
        final var scale = new DefaultRepresentativeFraction();
        scale.setDenominator(100);

        final Length resolution = Quantities.create(2, Units.METRE);
        metadata.setDistance(resolution);
        assertEquals(resolution, metadata.getDistance());
        assertNull(metadata.getEquivalentScale());
        loggings.assertNoUnexpectedLog();

        metadata.setEquivalentScale(scale);
        assertSame(scale, metadata.getEquivalentScale());
        assertNull(metadata.getDistance());
        loggings.assertNextLogContains("distance", "equivalentScale");
        loggings.assertNoUnexpectedLog();

        metadata.setDistance(null); // Expected to be a no-op.
        assertSame(scale, metadata.getEquivalentScale());
        assertNull(metadata.getDistance());

        metadata.setEquivalentScale(null);
        assertNull(metadata.getEquivalentScale());
        assertNull(metadata.getDistance());
        loggings.assertNoUnexpectedLog();
    }

    /**
     * Tests XML (un)marshalling of a resolution element. This test creates a {@link DefaultResolution}
     * instance which is expected to be marshalled as below (ignoring namespace declarations):
     *
     * {@snippet lang="xml" :
     *   <mri:MD_Resolution>
     *     <mri:distance>
     *       <gco:Distance uom="http://www.isotc211.org/2005/resources/uom/gmxUom.xml#xpointer(//*[@gml:id='m'])">1000.0</gco:Distance>
     *     </mri:distance>
     *   </mri:MD_Resolution>
     *   }
     *
     * @throws JAXBException if an error occurred while marshalling the element.
     */
    @Test
    public void testXML() throws JAXBException {
        final var resolution = new DefaultResolution();
        resolution.setDistance(Quantities.create(1000, Units.METRE));
        final String xml = marshal(resolution);
        assertXmlEquals(
                "<mri:MD_Resolution xmlns:mri=\"" + Namespaces.MRI + '"' +
                                  " xmlns:gco=\"" + Namespaces.GCO + "\">\n" +
                "  <mri:distance>\n" +
                "    <gco:Distance uom=\"" + UOM_URL + "#xpointer(//*[@gml:id='m'])\">1000.0</gco:Distance>\n" +
                "  </mri:distance>\n" +
                "</mri:MD_Resolution>", xml, "xmlns:*");

        assertEquals(resolution, unmarshal(DefaultResolution.class, xml));
        loggings.assertNoUnexpectedLog();
    }

    /**
     * Tests XML (un)marshalling of a resolution element using legacy XML schema.
     * This test creates a {@link DefaultResolution} instance which is expected to be marshalled as below
     * (ignoring namespace declarations):
     *
     * {@snippet lang="xml" :
     *   <gmd:MD_Resolution>
     *     <gmd:distance>
     *       <gco:Distance uom="http://www.isotc211.org/2005/resources/uom/gmxUom.xml#xpointer(//*[@gml:id='m'])">1000.0</gco:Distance>
     *     </gmd:distance>
     *   </gmd:MD_Resolution>
     *   }
     *
     * @throws JAXBException if an error occurred while marshalling the element.
     */
    @Test
    public void testLegacyXML() throws JAXBException {
        final var resolution = new DefaultResolution();
        resolution.setDistance(Quantities.create(1000, Units.METRE));
        final String xml = marshal(resolution, VERSION_2007);
        assertXmlEquals(
                "<gmd:MD_Resolution xmlns:gmd=\"" + LegacyNamespaces.GMD + '"' +
                                  " xmlns:gco=\"" + LegacyNamespaces.GCO + "\">\n" +
                "  <gmd:distance>\n" +
                "    <gco:Distance uom=\"" + UOM_URL + "#xpointer(//*[@gml:id='m'])\">1000.0</gco:Distance>\n" +
                "  </gmd:distance>\n" +
                "</gmd:MD_Resolution>", xml, "xmlns:*");

        assertEquals(resolution, unmarshal(DefaultResolution.class, xml));
        loggings.assertNoUnexpectedLog();
    }

    /**
     * Returns a geographic coordinate system with (latitude, longitude, height) axes.
     * Latitudes and longitudes are in degrees, heights are in metres.
     */
    private static CoordinateSystem geographic() {
        return new CoordinateSystemMock(
                new CoordinateSystemAxisMock("Latitude",  AxisDirection.NORTH, Units.DEGREE),
                new CoordinateSystemAxisMock("Longitude", AxisDirection.EAST,  Units.DEGREE),
                new CoordinateSystemAxisMock("Height",    AxisDirection.UP,    Units.METRE));
    }

    /**
     * Returns a projected coordinate system with (easting, northing, height, time) axes.
     * Units of measurement are intentionally different for each axis.
     */
    private static CoordinateSystem projected() {
        return new CoordinateSystemMock(
                new CoordinateSystemAxisMock("Easting",  AxisDirection.EAST,   Units.METRE),
                new CoordinateSystemAxisMock("Northing", AxisDirection.NORTH,  Units.KILOMETRE),
                new CoordinateSystemAxisMock("Height",   AxisDirection.UP,     Units.FOOT),
                new CoordinateSystemAxisMock("Time",     AxisDirection.FUTURE, Units.SECOND));
    }

    /**
     * Tests {@link DefaultResolution#ofValues(double[], CoordinateSystem)} with a geographic <abbr>CRS</abbr>.
     * The horizontal resolutions are expected to be merged in a single angular distance.
     */
    @Test
    public void testOfValuesInGeographicCRS() {
        final CoordinateSystem cs = geographic();
        final var horizontal = new DefaultResolution();
        final var vertical   = new DefaultResolution();
        horizontal.setAngularDistance(Quantities.create(0.02, Units.DEGREE));
        vertical.setVertical(Quantities.create(5, Units.METRE));
        assertArrayEquals(new DefaultResolution[] {horizontal, vertical},
                DefaultResolution.ofValues(new double[] {0.01, 0.02, 5}, cs));
    }

    /**
     * Tests {@link DefaultResolution#ofValues(double[], CoordinateSystem)} with a projected <abbr>CRS</abbr>.
     * The horizontal resolutions are expected to be merged in a single distance, which is the largest
     * resolution after conversion to the same units. The temporal axis is expected to be ignored.
     */
    @Test
    public void testOfValuesInProjectedCRS() {
        final CoordinateSystem cs = projected();
        final var horizontal = new DefaultResolution();
        final var vertical   = new DefaultResolution();
        horizontal.setDistance(Quantities.create(0.5, Units.KILOMETRE));
        vertical  .setVertical(Quantities.create(20,  Units.FOOT));
        assertArrayEquals(new DefaultResolution[] {horizontal, vertical},
                DefaultResolution.ofValues(new double[] {100, 0.5, 20, 3600}, cs));
        /*
         * Same test, but with the resolution on the easting axis greater than the northing one.
         */
        horizontal.setDistance(Quantities.create(800, Units.METRE));
        assertArrayEquals(new DefaultResolution[] {horizontal, vertical},
                DefaultResolution.ofValues(new double[] {800, 0.5, 20, 3600}, cs));
        /*
         * Only the temporal axis. No resolution is expected.
         */
        assertArrayEquals(new DefaultResolution[] {},
                DefaultResolution.ofValues(new double[] {Double.NaN, Double.NaN, Double.NaN, 3600}, cs));
    }

    /**
     * Tests {@link DefaultResolution#toValues(Resolution[], CoordinateSystem)}.
     * Resolutions are expected to be converted to the units of each axis.
     */
    @Test
    public void testToValues() {
        final var distance = new DefaultResolution();
        final var vertical = new DefaultResolution();
        final var angular  = new DefaultResolution();
        distance.setDistance(Quantities.create(2, Units.KILOMETRE));
        vertical.setVertical(Quantities.create(10, Units.METRE));
        angular .setAngularDistance(Quantities.create(30, Units.ARC_MINUTE));
        final Resolution[] resolutions = {distance, null, vertical, angular};
        final CoordinateSystem geographic = geographic();
        final CoordinateSystem projected  = projected();

        assertArrayEquals(new double[] {0.5, 0.5, 10},
                DefaultResolution.toValues(resolutions, geographic));

        assertArrayEquals(new double[] {2000, 2, 10 / 0.3048, Double.NaN},
                DefaultResolution.toValues(resolutions, projected), 1E-9);
    }
}
