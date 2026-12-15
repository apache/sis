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

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.image.BufferedImage;
import java.awt.image.DataBuffer;
import java.awt.image.DataBufferDouble;
import java.awt.image.WritableRaster;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import org.locationtech.jts.geom.Polygon;
import javax.measure.IncommensurableException;
import javax.measure.Quantity;
import org.opengis.coverage.CannotEvaluateException;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.operation.MathTransform;
import org.opengis.referencing.operation.TransformException;
import org.opengis.util.FactoryException;
import org.apache.sis.coverage.BandedCoverage;
import org.apache.sis.coverage.SampleDimension;
import org.apache.sis.coverage.grid.GridCoverage;
import org.apache.sis.coverage.grid.GridCoverageBuilder;
import org.apache.sis.coverage.grid.GridExtent;
import org.apache.sis.coverage.grid.GridGeometry;
import org.apache.sis.coverage.grid.PixelInCell;
import org.apache.sis.geometries.surface.Triangle;
import org.apache.sis.geometry.DirectPosition2D;
import org.apache.sis.geometry.wrapper.jts.JTS;
import org.apache.sis.image.PixelIterator;
import org.apache.sis.images.ImageBuilder;
import org.apache.sis.measure.Units;
import org.apache.sis.referencing.CRS;
import org.apache.sis.referencing.dggs.DiscreteGlobalGridReferenceSystem;
import org.apache.sis.referencing.dggs.Zone;
import org.apache.sis.referencing.operation.transform.MathTransforms;
import org.apache.sis.storage.BandedCoverageResource;
import org.apache.sis.storage.DataStoreException;
import org.apache.sis.storage.dggs.DiscreteGlobalGridSystems;
import org.apache.sis.storage.dggs.internal.shared.GridAsDiscreteGlobalGridResource;
import org.apache.sis.storage.dggs.internal.shared.IndexedDiscreteGlobalGridCoverage;
import org.apache.sis.storage.rs.CodeIterator;
import org.apache.sis.storage.rs.CodedCoverage;
import org.apache.sis.util.ArgumentChecks;
import org.apache.sis.util.Utilities;
import org.apache.sis.util.collection.BackingStoreException;


/**
 *
 * @author Johann Sorel (Geomatys)
 */
public class CoverageProcessor {

    /**
     *
     * @param resource
     * @param domain desired grid extent and resolution, not null.
     * @param range 0-based indices of sample dimensions to read, or {@code null} or an empty sequence for reading them all.
     * @return
     * @throws CannotEvaluateException
     * @throws DataStoreException
     */
    public GridCoverage resample(BandedCoverageResource resource, final GridGeometry domain, int... range) throws CannotEvaluateException, DataStoreException {
        ArgumentChecks.ensureNonNull("resource", resource);
        ArgumentChecks.ensureNonNull("domain", domain);

        try {
            final BandedCoverage coverage = resource.read(domain, range);

            if (coverage instanceof CodedCoverage bce) {
                return resample(bce, domain);
            }
            if (coverage instanceof TINCoverage tin) {
                return resample(tin, domain);
            }

            if (coverage.getSampleDimensions().size() != 1) {
                throw new CannotEvaluateException("Only single band sampling supported in current implementation.");
            }

            final GridExtent extent = domain.getExtent();
            final int width = Math.toIntExact(extent.getSize(0));
            final int height = Math.toIntExact(extent.getSize(1));
            final long lowX = extent.getLow(0);
            final long lowY = extent.getLow(1);
            final MathTransform gridToCRS = domain.getGridToCRS(PixelInCell.CELL_CENTER);

            // Verify no overflow is possible before allowing any array
            final int nbPts = Math.multiplyExact(width, height);
            final int xyLength = Math.multiplyExact(nbPts, 2);
            final double[] xyGrid = new double[xyLength];
            final double[] z = new double[nbPts];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int idx = (y * width + x) * 2;
                    xyGrid[idx] = lowX + x;
                    xyGrid[idx+1] = lowY + y;
                }
            }

            //convert to resulting coverage crs
            final double[] xyResult;
            final CoordinateReferenceSystem crs2d = CRS.getHorizontalComponent(resource.getEnvelope().get().getCoordinateReferenceSystem());
            final CoordinateReferenceSystem gridCrs2d = CRS.getHorizontalComponent(domain.getReferenceSystem());
            if (!CRS.equivalent(gridCrs2d, crs2d)) {
                MathTransform trs = CRS.findOperation(gridCrs2d, crs2d, null).getMathTransform();
                trs = MathTransforms.concatenate(gridToCRS, trs);
                xyResult = xyGrid;
                trs.transform(xyResult, 0, xyResult, 0, xyResult.length/2);
            } else {
                gridToCRS.transform(xyGrid, 0, xyGrid, 0, xyGrid.length/2);
                xyResult = xyGrid;
            }

            final ThreadLocal<BandedCoverage.Evaluator> tl = new ThreadLocal<>();
            IntStream.range(0, xyResult.length/2).parallel().forEach((int i) -> {
                BandedCoverage.Evaluator evaluator = tl.get();
                if (evaluator == null) {
                    evaluator = coverage.evaluator();
                    evaluator.setNullIfOutside(true);
                    tl.set(evaluator);
                }
                final DirectPosition2D dp = new DirectPosition2D();
                dp.x = xyResult[i*2];
                dp.y = xyResult[i*2+1];
                final double[] sample = evaluator.apply(dp);
                if (sample != null) {
                    z[i] = sample[0];
                } else {
                    z[i] = Double.NaN;
                }
            });
            return new GridCoverageBuilder()
                    .setDomain(domain)
                    .setRanges(coverage.getSampleDimensions())
                    .setValues(new DataBufferDouble(z, z.length), new Dimension(width, height))
                    .build();
        } catch (TransformException | FactoryException ex) {
            throw new CannotEvaluateException(ex.getMessage(), ex);
        }
    }

    public GridCoverage resample(CodedCoverage source, GridGeometry tileArea) throws CannotEvaluateException {
        if (source instanceof IndexedDiscreteGlobalGridCoverage idgc) {
            try {
                final List<Object> zones = idgc.getZones();
                final Quantity samplingResolution = GridAsDiscreteGlobalGridResource.computeAverageResolution(tileArea);
                final DiscreteGlobalGridReferenceSystem.Coder coder = idgc.getDomain().getReferenceSystem().createCoder();
                coder.setPrecisionLevel(coder.decode(zones.get(0)).getLocationType().getRefinementLevel());
                final Quantity coverageResolution = coder.getPrecision(null);
                final double coverageResM = coverageResolution.to(Units.METRE).getValue().doubleValue();
                final double samplingResM = samplingResolution.to(Units.METRE).getValue().doubleValue();

                //choose the most efficiant resampling strategy
                if (coverageResM > (4 * samplingResM)) {
                    return resampleByMask(idgc, tileArea);
                } else {
                    return resampleByEvaluator(source, tileArea);
                }
            } catch (TransformException | IncommensurableException ex) {
                return resampleByMask(idgc, tileArea);
            }
        } else {
            return resampleByEvaluator(source, tileArea);
        }
    }

    protected GridCoverage resampleByEvaluator(CodedCoverage source, GridGeometry tileArea) throws CannotEvaluateException {
        final List<SampleDimension> sampleDimensions = source.getSampleDimensions();

        try {
            final GridExtent extent = tileArea.getExtent();
            final int width = Math.toIntExact(extent.getSize(0));
            final int height = Math.toIntExact(extent.getSize(1));
            final long lowX = extent.getLow(0);
            final long lowY = extent.getLow(1);
            final MathTransform gridToCRS = tileArea.getGridToCRS(PixelInCell.CELL_CENTER);
            final BufferedImage image = new ImageBuilder()
                    .setSize(width, height)
                    .setNumBands(sampleDimensions.size())
                    .setDataType(DataBuffer.TYPE_DOUBLE)
                    .createBufferedImage();
            final WritableRaster raster = image.getRaster();

            // Verify no overflow is possible before allocating any array
            final int nbPts = Math.multiplyExact(width, height);
            final int xyLength = Math.multiplyExact(nbPts, 2);
            final double[] xyGrid = new double[xyLength];
            for (int y=0;y<height;y++) {
                for (int x=0;x<width;x++) {
                    int idx = (y * width + x) * 2;
                    xyGrid[idx] = lowX + x;
                    xyGrid[idx+1] = lowY + y;
                }
            }

            //convert to crs
            final double[] xyTin;
            final CoordinateReferenceSystem crs2d = CRS.getHorizontalComponent(source.getCoordinateReferenceSystem());
            final CoordinateReferenceSystem gridCrs2d = CRS.getHorizontalComponent(tileArea.getReferenceSystem());
            if (!Utilities.equalsIgnoreMetadata(gridCrs2d, crs2d)) {
                MathTransform trs = CRS.findOperation(gridCrs2d, crs2d, null).getMathTransform();
                trs = MathTransforms.concatenate(gridToCRS, trs);
                xyTin = xyGrid;
                trs.transform(xyTin, 0, xyTin, 0, xyTin.length/2);
            } else {
                gridToCRS.transform(xyGrid, 0, xyGrid, 0, xyGrid.length/2);
                xyTin = xyGrid;
            }

            final BandedCoverage.Evaluator evaluator = source.evaluator();
            evaluator.setNullIfOutside(true);
            final double[] none = new double[raster.getNumBands()];
            Arrays.fill(none, Double.NaN);

            final ThreadLocal<BandedCoverage.Evaluator> evaluators = ThreadLocal.withInitial(() -> {
                BandedCoverage.Evaluator eval = source.evaluator();
                eval.setNullIfOutside(true);
                return eval;
            });

            IntStream.range(0, xyTin.length/2).parallel().forEach((int i) -> {
                int imgx = i % width;
                int imgy = i / width;
                final DirectPosition2D dp = new DirectPosition2D();
                dp.x = xyTin[i*2];
                dp.y = xyTin[i*2+1];
                final double[] sample = evaluators.get().apply(dp);
                if (sample != null) {
                    raster.setPixel(imgx, imgy, sample);
                } else {
                    raster.setPixel(imgx, imgy, none);
                }
            });
            return new GridCoverageBuilder()
                    .setDomain(tileArea)
                    .setRanges(sampleDimensions)
                    .setValues(raster)
                    .build();
        } catch (TransformException | FactoryException ex) {
            throw new CannotEvaluateException(ex.getMessage(), ex);
        }
    }

    /**
     * Resamples a TIN coverage on the given grid.
     * Pixels whose center is inside a triangle get the interpolated sample values, other pixels are NaN.
     *
     * <ul>
     *   <li>The grid must be two-dimensional.</li>
     *   <li>The returned coverage has a grid extent starting at zero.</li>
     * </ul>
     *
     * @param  source    the TIN coverage to resample.
     * @param  tileArea  the grid on which to resample.
     * @return the resampled coverage, with the sample dimensions of the source.
     * @throws CannotEvaluateException if the source has no sample dimension,
     *         or if its triangles cannot be transformed to the grid.
     */
    public GridCoverage resample(final TINCoverage source, GridGeometry tileArea) throws CannotEvaluateException {
        final List<SampleDimension> sampleDimensions = source.getSampleDimensions();
        if (sampleDimensions.isEmpty()) {
            throw new CannotEvaluateException("The TIN coverage has no sample dimension.");
        }
        final String[] attributes = new String[sampleDimensions.size()];
        for (int i = 0; i < attributes.length; i++) {
            attributes[i] = sampleDimensions.get(i).getName().toString();
        }
        tileArea = CoverageUtilities.forceLowerToZero(tileArea);
        try {
            final GridExtent extent = tileArea.getExtent();
            final double[] fillValue = new double[attributes.length];
            Arrays.fill(fillValue, Double.NaN);
            final BufferedImage image = new ImageBuilder()
                    .setSize(Math.toIntExact(extent.getSize(0)), Math.toIntExact(extent.getSize(1)))
                    .setNumBands(attributes.length)
                    .setDataType(DataBuffer.TYPE_DOUBLE)
                    .setFillValue(fillValue)
                    .createBufferedImage();
            final WritableRaster raster = image.getRaster();

            final CoordinateReferenceSystem tinCrs2D  = CRS.getHorizontalComponent(source.getDomain().getReferenceSystem());
            final CoordinateReferenceSystem gridCrs2D = CRS.getHorizontalComponent(tileArea.getReferenceSystem());
            final MathTransform tinToGrid = MathTransforms.concatenate(
                    CRS.findOperation(tinCrs2D, gridCrs2D, null).getMathTransform(),
                    tileArea.getGridToCRS(PixelInCell.CELL_CENTER).inverse());

            final TriangleRasterizer rasterizer = new TriangleRasterizer(raster, tinToGrid, attributes);
            try (Stream<Triangle> triangles = source.getPatches(tileArea.getEnvelope())) {
                triangles.parallel().forEach((Triangle triangle) -> {
                    try {
                        rasterizer.draw(triangle);
                    } catch (TransformException e) {
                        throw new BackingStoreException(e);
                    }
                });
            } catch (BackingStoreException e) {
                throw e.unwrapOrRethrow(TransformException.class);
            }
            return new GridCoverageBuilder()
                    .setDomain(tileArea)
                    .setRanges(sampleDimensions)
                    .setValues(raster)
                    .build();
        } catch (TransformException | FactoryException ex) {
            throw new CannotEvaluateException(ex.getMessage(), ex);
        }
    }

    private GridCoverage resampleByMask(IndexedDiscreteGlobalGridCoverage source, GridGeometry tileArea) throws CannotEvaluateException {
        final List<SampleDimension> sampleDimensions = source.getSampleDimensions();
        final DiscreteGlobalGridReferenceSystem dggrs = source.getDomain().getReferenceSystem();
        final List<Object> zones = source.getZones();

        try {
            tileArea = CoverageUtilities.forceLowerToZero(tileArea);

            //start by creating a mask
            final GridExtent extent = tileArea.getExtent();
            final int width = Math.toIntExact(extent.getSize(0));
            final int height = Math.toIntExact(extent.getSize(1));
            final MathTransform gridToCRS = tileArea.getGridToCRS(PixelInCell.CELL_CENTER);
            final BufferedImage maskImage = new ImageBuilder()
                    .setSize(width, height)
                    .setNumBands(1)
                    .setDataType(DataBuffer.TYPE_BYTE)
                    .createBufferedImage();
            final Graphics2D g = maskImage.createGraphics();
            g.setColor(Color.WHITE);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
            final WritableRaster maskRaster = maskImage.getRaster();
            final Rectangle imgRect = new Rectangle(width, height);
            final Area bbox = new Area(imgRect);

            final MathTransform zoneToCrs = CRS.findOperation(dggrs.getGridSystem().getCoordinateReferenceSystem(), tileArea.getReferenceSystem(), null).getMathTransform();
            final MathTransform zoneToGrid = MathTransforms.concatenate(zoneToCrs, gridToCRS.inverse());

            //prepare the coverage
            final double[] fillValue = new double[sampleDimensions.size()];
            Arrays.fill(fillValue, Double.NaN);
            final BufferedImage image = new ImageBuilder()
                    .setSize(width, height)
                    .setNumBands(sampleDimensions.size())
                    .setDataType(DataBuffer.TYPE_DOUBLE)
                    .setFillValue(fillValue)
                    .createBufferedImage();
            final WritableRaster raster = image.getRaster();

            final DiscreteGlobalGridReferenceSystem.Coder coder = dggrs.createCoder();
            final CodeIterator zoneIterator = source.createIterator();
            double[] cell = null;
            final long nanLong = Double.doubleToRawLongBits(Double.NaN);
            while (zoneIterator.next()) {

                //check if we have some data
                cell = zoneIterator.getCell(cell);
                boolean allNaN = true;
                for (double d : cell) {
                    if (Double.doubleToRawLongBits(d) != nanLong) {
                        //need exact NaN test, multiple NaN may be used, we skip only this one
                        allNaN = false;
                    }
                }
                if (allNaN) continue;


                final int[] position = zoneIterator.getPosition();
                final Object zid = zones.get(position[0]);
                final Zone zone = coder.decode(zid);
                final Polygon polygon = DiscreteGlobalGridSystems.toJTSPolygon(zone.getGeographicExtent());
                final Shape shape = JTS.asShape(JTS.transform(polygon, zoneToGrid));
                final Area area = new Area(shape);
                area.intersect(bbox);
                if (!area.isEmpty()) {
                    g.fill(area);
                    Rectangle bounds = area.getBounds();

                    //fill the corresponding pixel in the target
                    final PixelIterator rite = new PixelIterator.Builder().setRegionOfInterest(bounds).create(maskImage);
                    while (rite.next()) {
                        if (rite.getSample(0) != 0) {
                            Point pt = rite.getPosition();
                            raster.setPixel(pt.x, pt.y, cell);
                            maskRaster.setSample(pt.x, pt.y, 0, 0);
                        }
                    }
                }
            }

            g.dispose();

            return new GridCoverageBuilder()
                    .setDomain(tileArea)
                    .setRanges(source.getSampleDimensions())
                    .setValues(raster)
                    .build();
        } catch (TransformException | FactoryException ex) {
            throw new CannotEvaluateException(ex.getMessage(), ex);
        }
    }

}
