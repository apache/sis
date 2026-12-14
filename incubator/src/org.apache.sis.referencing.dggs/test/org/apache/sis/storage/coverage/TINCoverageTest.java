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
package org.apache.sis.storage.coverage;

import java.util.List;
import java.util.Optional;
import org.opengis.coverage.CannotEvaluateException;
import org.opengis.coverage.PointOutsideCoverageException;
import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.util.FactoryException;
import org.apache.sis.coverage.BandedCoverage;
import org.apache.sis.coverage.Domain;
import org.apache.sis.coverage.SampleDimension;
import org.apache.sis.coverage.grid.GridCoverage;
import org.apache.sis.coverage.grid.GridExtent;
import org.apache.sis.coverage.grid.GridGeometry;
import org.apache.sis.coverage.grid.PixelInCell;
import org.apache.sis.geometries.GeometryCollection;
import org.apache.sis.geometries.GeometryFactory;
import org.apache.sis.geometries.GeometryType;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.mesh.MeshPrimitive;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.geometry.DirectPosition2D;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.maths.NDArrays;
import org.apache.sis.referencing.CRS;
import org.apache.sis.referencing.CommonCRS;
import org.apache.sis.referencing.operation.matrix.Matrix3;
import org.apache.sis.referencing.operation.transform.MathTransforms;
import org.apache.sis.storage.AbstractResource;
import org.apache.sis.storage.BandedCoverageResource;
import org.apache.sis.storage.DataStoreException;

// Test dependencies
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;


/**
 * Tests {@link TINCoverage}, {@link TINEvaluator} and the TIN resampling of {@link CoverageProcessor}.
 *
 * <p>The TIN is a 10×10 square split along its diagonal into two triangles,
 * (0,0)-(10,0)-(10,10) and (0,0)-(10,10)-(0,10).
 * Corner heights are 0, 10, 20 and 10, corner temperatures are 100, 200, 300 and 400.
 * The temperature is 100 + 10x + 10y in the first triangle and 100 − 10x + 30y in the second one.</p>
 *
 * @author Johann Sorel (Geomatys)
 */
public class TINCoverageTest {
    /**
     * Tolerance on interpolated values.
     */
    private static final double TOLERANCE = 1e-9;

    /**
     * The three-dimensional coordinate reference system of the TIN.
     */
    static final CoordinateReferenceSystem CRS3D;
    static {
        try {
            CRS3D = CRS.compound(CommonCRS.WGS84.normalizedGeographic(), CommonCRS.Vertical.ELLIPSOIDAL.crs());
        } catch (FactoryException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    /**
     * Creates a new test case.
     */
    public TINCoverageTest() {
    }

    /**
     * Creates the two-triangle square described in the class Javadoc.
     */
    static MeshPrimitive.Triangles square() {
        final MeshPrimitive.Triangles primitive = new MeshPrimitive.Triangles();
        primitive.setPositions(NDArrays.of(CRS3D,
                 0.0,  0.0,  0.0,
                10.0,  0.0, 10.0,
                10.0, 10.0, 20.0,
                 0.0, 10.0, 10.0));
        primitive.setIndex(NDArrays.ofUnsigned(1, 0, 1, 2, 0, 2, 3));
        primitive.setAttribute("temperature", NDArrays.of(1, 100.0, 200.0, 300.0, 400.0));
        return primitive;
    }

    /**
     * Minimal TIN coverage with a single "temperature" sample dimension.
     */
    private static final class TestCoverage extends TINCoverage {
        private final GeometryCollection<MeshPrimitive.Triangles> geometry;

        TestCoverage() {
            geometry = GeometryFactory.DEFAULT.createGeometryCollection(CRS3D, square());
        }

        @Override
        public GeometryCollection<MeshPrimitive.Triangles> getGeometry() {
            return geometry;
        }

        @Override
        public List<SampleDimension> getSampleDimensions() {
            return List.of(new SampleDimension.Builder().setName("temperature").build());
        }
    }

    /**
     * Creates a two-dimensional envelope in the horizontal CRS of the TIN.
     */
    private static GeneralEnvelope envelope2D(final double xmin, final double xmax, final double ymin, final double ymax) {
        final GeneralEnvelope envelope = new GeneralEnvelope(CommonCRS.WGS84.normalizedGeographic());
        envelope.setRange(0, xmin, xmax);
        envelope.setRange(1, ymin, ymax);
        return envelope;
    }

    /**
     * Tests {@link TINCoverage#getDomain()}.
     */
    @Test
    public void testDomain() throws Exception {
        final GeometricDomain domain = new TestCoverage().getDomain();
        assertEquals(GeometryType.TIN, domain.getGeometryType());
        assertTrue(CRS.equivalent(CRS3D, domain.getReferenceSystem()));
        final Envelope envelope = domain.getEnvelope();
        assertEquals( 0, envelope.getMinimum(0));
        assertEquals(10, envelope.getMaximum(0));
        assertEquals( 0, envelope.getMinimum(1));
        assertEquals(10, envelope.getMaximum(1));
        assertEquals( 0, envelope.getMinimum(2));
        assertEquals(20, envelope.getMaximum(2));
        assertEquals(0, domain.getTemporalExtent().length);
        assertArrayEquals(new double[] {7.0710678118654755, 7.0710678118654755, Double.NaN}, domain.getResolution(true), TOLERANCE);
        assertNull(domain.getResolution(false));
    }

    /**
     * Tests {@link TINCoverage#getEnvelope()}.
     */
    @Test
    public void testEnvelope() {
        final TINCoverage coverage = new TestCoverage();
        final Envelope envelope = coverage.getEnvelope().orElseThrow();
        assertEquals(10, envelope.getMaximum(0));
        assertEquals(20, envelope.getMaximum(2));
    }

    /**
     * Tests {@link TINCoverage#getPatches(Envelope)}.
     */
    @Test
    public void testGetPatches() throws Exception {
        final TINCoverage coverage = new TestCoverage();
        assertEquals(2, coverage.getPatches(null).count());
        assertEquals(2, coverage.getPatches(envelope2D(6, 9, 1, 2)).count());
        assertEquals(0, coverage.getPatches(envelope2D(20, 30, 0, 10)).count());
    }

    /**
     * Tests {@link TINCoverage#values()}.
     */
    @Test
    public void testValues() {
        assertEquals(2, new TestCoverage().values().filter(Triangle.class::isInstance).count());
    }

    /**
     * Tests {@link TINEvaluator#getCoverage()}.
     */
    @Test
    public void testEvaluatorCoverage() {
        final TINCoverage coverage = new TestCoverage();
        assertSame(coverage, coverage.evaluator().getCoverage());
    }

    /**
     * Tests evaluation inside the first triangle.
     * Barycentric weights at (7.5, 2.5) are 0.25, 0.5 and 0.25.
     */
    @Test
    public void testEvaluateFirstTriangle() {
        final TINEvaluator evaluator = new TestCoverage().evaluator();
        assertArrayEquals(new double[] {200}, evaluator.apply(new DirectPosition2D(7.5, 2.5)), TOLERANCE);
        final Point point = evaluator.evaluate(new DirectPosition2D(7.5, 2.5));
        assertEquals(10, point.getPosition().get(2), TOLERANCE);
    }

    /**
     * Tests evaluation inside the second triangle.
     * Barycentric weights at (2.5, 7.5) are 0.25, 0.25 and 0.5.
     */
    @Test
    public void testEvaluateSecondTriangle() {
        final TINEvaluator evaluator = new TestCoverage().evaluator();
        assertArrayEquals(new double[] {300}, evaluator.apply(new DirectPosition2D(2.5, 7.5)), TOLERANCE);
    }

    /**
     * Tests evaluation on the diagonal shared by both triangles.
     */
    @Test
    public void testEvaluateSharedEdge() {
        final TINEvaluator evaluator = new TestCoverage().evaluator();
        assertArrayEquals(new double[] {150}, evaluator.apply(new DirectPosition2D(2.5, 2.5)), TOLERANCE);
    }

    /**
     * Tests evaluation outside the TIN.
     */
    @Test
    public void testEvaluateOutside() {
        final TINEvaluator evaluator = new TestCoverage().evaluator();
        assertThrows(PointOutsideCoverageException.class, () -> evaluator.apply(new DirectPosition2D(15, 5)));
        evaluator.setNullIfOutside(true);
        assertNull(evaluator.apply(new DirectPosition2D(15, 5)));
        assertNull(evaluator.evaluate(new DirectPosition2D(15, 5)));
    }

    /**
     * Tests evaluation of a position in a CRS with (latitude, longitude) axis order.
     */
    @Test
    public void testEvaluateOtherCRS() {
        final TINEvaluator evaluator = new TestCoverage().evaluator();
        assertArrayEquals(new double[] {200}, evaluator.apply(new DirectPosition2D(CommonCRS.WGS84.geographic(), 2.5, 7.5)), TOLERANCE);
    }
    /**
     * Not-a-number, for readability of expected rasters.
     */
    private static final double NaN = Double.NaN;

    /**
     * Expected temperatures on the grid of {@link #testResample()}, row by row.
     */
    private static final double[] RESAMPLED = {
        125, 155, 185, NaN,
        175, 175, 205, NaN,
        235, 205, 225, NaN,
        295, 265, 245, NaN
    };

    /**
     * Returns all samples of the first band of the given coverage, row by row.
     */
    private static double[] samples(final GridCoverage coverage) {
        return samples(coverage, 0);
    }

    /**
     * Returns all samples of the given band of the given coverage, row by row.
     */
    private static double[] samples(final GridCoverage coverage, final int band) {
        return coverage.render(null).getData().getSamples(0, 0, 4, 4, band, (double[]) null);
    }

    /**
     * Tests {@link CoverageProcessor#resample(TINCoverage, GridGeometry)} on a 4×4 grid.
     * Pixel centers are at x = 1.5, 4.5, 7.5, 10.5 and y = 1, 3, 5, 7.
     * The last column is outside the TIN.
     */
    @Test
    public void testResample() {
        final GridGeometry grid = new GridGeometry(new GridExtent(4, 4), PixelInCell.CELL_CENTER,
                MathTransforms.linear(new Matrix3(3, 0, 1.5,  0, 2, 1,  0, 0, 1)), CommonCRS.WGS84.normalizedGeographic());
        assertArrayEquals(RESAMPLED, samples(new CoverageProcessor().resample(new TestCoverage(), grid)), TOLERANCE);
    }

    /**
     * Tests resampling on a grid in a CRS with (latitude, longitude) axis order.
     * The grid is the transpose of the grid of {@link #testResample()}.
     */
    @Test
    public void testResampleOtherCRS() {
        final GridGeometry grid = new GridGeometry(new GridExtent(4, 4), PixelInCell.CELL_CENTER,
                MathTransforms.linear(new Matrix3(2, 0, 1,  0, 3, 1.5,  0, 0, 1)), CommonCRS.WGS84.geographic());
        assertArrayEquals(new double[] {
                125, 175, 235, 295,
                155, 175, 205, 265,
                185, 205, 225, 245,
                NaN, NaN, NaN, NaN
            }, samples(new CoverageProcessor().resample(new TestCoverage(), grid)), TOLERANCE);
    }

    /**
     * Tests that a TIN coverage without sample dimension cannot be resampled.
     */
    @Test
    public void testResampleWithoutSampleDimension() {
        final MeshPrimitive.Triangles primitive = square();
        primitive.setAttribute("temperature", null);
        final PreparedTINCoverage coverage = new PreparedTINCoverage(primitive);
        final GridGeometry grid = new GridGeometry(new GridExtent(4, 4), PixelInCell.CELL_CENTER,
                MathTransforms.identity(2), CommonCRS.WGS84.normalizedGeographic());
        assertThrows(CannotEvaluateException.class, () -> new CoverageProcessor().resample(coverage, grid));
    }

    /**
     * Tests that {@link CoverageProcessor#resample(BandedCoverageResource, GridGeometry, int...)}
     * rasterizes the triangles of a TIN coverage on all bands.
     */
    @Test
    public void testResampleResource() throws Exception {
        final MeshPrimitive.Triangles primitive = square();
        primitive.setAttribute("depth", NDArrays.of(1, 1.0, 2.0, 3.0, 4.0));
        final TINCoverage coverage = new PreparedTINCoverage(primitive,
                new SampleDimension.Builder().setName("temperature").build(),
                new SampleDimension.Builder().setName("depth").build());
        final BandedCoverageResource resource = new TINResource(coverage);
        final GridGeometry grid = new GridGeometry(new GridExtent(4, 4), PixelInCell.CELL_CENTER,
                MathTransforms.linear(new Matrix3(3, 0, 1.5,  0, 2, 1,  0, 0, 1)), CommonCRS.WGS84.normalizedGeographic());
        final GridCoverage result = new CoverageProcessor().resample(resource, grid);
        assertArrayEquals(RESAMPLED, samples(result, 0), TOLERANCE);
        assertArrayEquals(new double[] {
                1.25, 1.55, 1.85, NaN,
                1.75, 1.75, 2.05, NaN,
                2.35, 2.05, 2.25, NaN,
                2.95, 2.65, 2.45, NaN
            }, samples(result, 1), TOLERANCE);
    }

    /**
     * A resource giving a TIN coverage.
     */
    private static final class TINResource extends AbstractResource implements BandedCoverageResource {
        private final TINCoverage coverage;

        TINResource(final TINCoverage coverage) {
            super((AbstractResource) null);
            this.coverage = coverage;
        }

        @Override
        public Optional<Envelope> getEnvelope() {
            return coverage.getEnvelope();
        }

        @Override
        public Domain getDomain() {
            return coverage.getDomain();
        }

        @Override
        public List<SampleDimension> getSampleDimensions() {
            return coverage.getSampleDimensions();
        }

        @Override
        public BandedCoverage read(final Domain domain, final int... range) throws DataStoreException {
            return coverage;
        }
    }
}
