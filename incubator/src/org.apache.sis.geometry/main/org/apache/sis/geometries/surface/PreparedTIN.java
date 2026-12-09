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
package org.apache.sis.geometries.surface;

import java.util.Arrays;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.opengis.coverage.CannotEvaluateException;
import org.opengis.geometry.Envelope;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.operation.MathTransform;
import org.opengis.referencing.operation.TransformException;
import org.opengis.util.FactoryException;
import org.apache.sis.geometries.DataPoints;
import org.apache.sis.geometries.Geometries;
import org.apache.sis.geometries.Geometry;
import org.apache.sis.geometries.Point;
import org.apache.sis.geometries.DataPointsType;
import org.apache.sis.geometries.index.Orthtree;
import org.apache.sis.geometry.Envelopes;
import org.apache.sis.geometry.GeneralEnvelope;
import org.apache.sis.maths.Vector;
import org.apache.sis.maths.DataType;
import org.apache.sis.referencing.CRS;
import org.apache.sis.util.ArgumentChecks;


/**
 * Decorate a TIN, adding optimized search capabilities.
 *
 * @author Johann Sorel (Geomatys)
 */
public sealed interface PreparedTIN extends TIN
        permits PreparedTIN.Single,
                PreparedTIN.Multi
{

    /**
     * Triangles intersecting given area.
     * @param env searched area, null for all triangles.
     * @throws org.opengis.referencing.operation.TransformException if envelope transform to TIN crs fails
     */
    Stream<Triangle> getPatches(org.opengis.geometry.Envelope env) throws TransformException;

    /**
     * Returns the horizontal part of the given envelope, from its first two axes.
     */
    private static GeneralEnvelope horizontal(final Envelope envelope) {
        final GeneralEnvelope box = new GeneralEnvelope(2);
        box.setRange(0, envelope.getMinimum(0), envelope.getMaximum(0));
        box.setRange(1, envelope.getMinimum(1), envelope.getMaximum(1));
        return box;
    }

    /**
     * Returns an index of the given items by their horizontal boxes, or {@code null} if the region is not finite.
     *
     * @param region  union of the boxes.
     * @param boxes   the items with their horizontal boxes.
     */
    private static <T> Orthtree<T> createIndex(final GeneralEnvelope region, final Map<T, GeneralEnvelope> boxes) {
        if (region == null || !Double.isFinite(region.getSpan(0)) || !Double.isFinite(region.getSpan(1))) {
            return null;
        }
        final Orthtree<T> index = new Orthtree<>(region);
        index.insertAll(boxes);
        return index;
    }

    static PreparedTIN create(Collection<TIN> tin) {
        return create(tin.toArray(TIN[]::new));
    }

    static PreparedTIN create(TIN... tin) {
        if (tin.length == 0) throw new IllegalArgumentException("At least one TIN must be provided");
        if (tin.length == 1) return new Single(tin[0]);
        final Single[] singles = new Single[tin.length];
        for (int i = 0; i < tin.length; i++) singles[i] = new Single(tin[i]);
        return new Multi(singles);
    }

    final class Single implements PreparedTIN {

        private final TIN base;
        private final CoordinateReferenceSystem crs;
        private final CoordinateReferenceSystem crs2d;

        /** The triangles of the TIN, read once. */
        private final Triangle[] patches;

        /** Indices in {@link #patches} by horizontal box, or {@code null} if the TIN has no triangle. */
        private final Orthtree<Integer> index;

        public Single(TIN base) {
            ArgumentChecks.ensureNonNull("tin", base);
            this.base = base;
            this.crs = base.getCoordinateReferenceSystem();
            this.crs2d = CRS.getHorizontalComponent(this.crs);
            ArgumentChecks.ensureNonNull("Horizontal CRS", crs2d);
            patches = new Triangle[base.getNumPatches()];
            final Map<Integer, GeneralEnvelope> boxes = new LinkedHashMap<>(2 * patches.length);
            GeneralEnvelope region = null;
            for (int i = 0; i < patches.length; i++) {
                patches[i] = base.getPatchN(i);
                final GeneralEnvelope box = horizontal(patches[i].getEnvelope());
                boxes.put(i, box);
                if (region == null) region = new GeneralEnvelope(box);
                else region.add(box);
            }
            index = createIndex(region, boxes);
        }

        /**
         * Returns all the triangles, in the order of the TIN.
         */
        private Stream<Triangle> all() {
            return Arrays.stream(patches);
        }

        @Override
        public Stream<Triangle> getPatches(org.opengis.geometry.Envelope env) throws TransformException {
            if (env == null) {
                return all();
            }
            if (index == null) {
                return Stream.empty();
            }
            final CoordinateReferenceSystem envCrs = env.getCoordinateReferenceSystem();
            if (!(CRS.equivalent(envCrs, crs) || CRS.equivalent(envCrs, crs2d))) {
                env = Envelopes.transform(env, crs2d);
            }
            return index.intersecting(horizontal(env)).stream().map((Integer i) -> patches[i]);
        }

        @Override
        public int getNumPatches() {
            return base.getNumPatches();
        }

        @Override
        public Triangle getPatchN(int n) {
            return base.getPatchN(n);
        }

        @Override
        public CoordinateReferenceSystem getCoordinateReferenceSystem() {
            return base.getCoordinateReferenceSystem();
        }

        @Override
        public void setCoordinateReferenceSystem(CoordinateReferenceSystem cs) throws IllegalArgumentException {
            throw new IllegalArgumentException("CoordinateReferenceSystem cannot be changed on PreparedTIN");
        }

        @Override
        public Envelope getEnvelope() {
            return base.getEnvelope();
        }

        @Override
        public Geometry getBoundary() {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public boolean isEmpty() {
            return base.isEmpty();
        }

        @Override
        public DataPointsType getDataPointsType() {
            return base.getDataPointsType();
        }
    }

    final class Multi implements PreparedTIN {

        private final Single[] base;

        /** The TINs by horizontal box, or {@code null} if no TIN has a finite envelope. */
        private final Orthtree<Single> index;
        private GeneralEnvelope all;
        private boolean empty = true;
        private int nbPatches;
        private int[] offsets;

        public Multi(Single... base) {
            this.base = base;
            this.offsets = new int[base.length];
            final Map<Single, GeneralEnvelope> boxes = new IdentityHashMap<>(base.length);
            for (int i = 0; i < base.length; i++) {
                final Envelope env = base[i].getEnvelope();
                boxes.put(base[i], horizontal(env));
                if (all == null) all = new GeneralEnvelope(env);
                else all.add(env);
                empty &= base[i].isEmpty();
                offsets[i] = nbPatches;
                nbPatches += base[i].getNumPatches();
            }
            index = createIndex((all != null) ? horizontal(all) : null, boxes);
        }

        @Override
        public Stream<Triangle> getPatches(org.opengis.geometry.Envelope env) throws TransformException {
            if (env == null) {
                return Arrays.stream(base).flatMap(Single::all);
            }
            if (index == null) {
                return Stream.empty();
            }
            final CoordinateReferenceSystem envCrs = env.getCoordinateReferenceSystem();
            if (!(CRS.equivalent(envCrs, base[0].crs) || CRS.equivalent(envCrs, base[0].crs2d))) {
                env = Envelopes.transform(env, base[0].crs2d);
            }
            final Stream<Single> stream = index.intersecting(horizontal(env)).stream();
            final org.opengis.geometry.Envelope fenv = env;
            return stream.flatMap((Single t) -> {
                try {
                    return t.getPatches(fenv);
                } catch (TransformException ex) {
                    //won't happen
                    throw new RuntimeException(ex);
                }
            });
        }

        @Override
        public int getNumPatches() {
            return nbPatches;
        }

        @Override
        public Triangle getPatchN(int n) {
            int idx = Arrays.binarySearch(offsets, n);
            if (idx < 0) idx = (-(idx) - 1) -1;
            return base[idx].getPatchN(n - offsets[idx]);
        }

        @Override
        public CoordinateReferenceSystem getCoordinateReferenceSystem() {
            return base[0].getCoordinateReferenceSystem();
        }

        @Override
        public void setCoordinateReferenceSystem(CoordinateReferenceSystem cs) throws IllegalArgumentException {
            throw new IllegalArgumentException("CoordinateReferenceSystem cannot be changed on PreparedTIN");
        }

        @Override
        public Envelope getEnvelope() {
            return all;
        }

        @Override
        public Geometry getBoundary() {
            throw new UnsupportedOperationException("Not supported yet.");
        }

        @Override
        public boolean isEmpty() {
            return empty;
        }

        @Override
        public DataPointsType getDataPointsType() {
            return base[0].getDataPointsType();
        }
    }

    default Evaluator evaluator() {
        return new Evaluator(this);
    }

    public static final class Evaluator {

        private final PreparedTIN tin;
        private double epsilon = Double.NaN;
        private final CoordinateReferenceSystem tincrs;
        //cache last position crs
        private CoordinateReferenceSystem lastCrs;
        private MathTransform lastTransform;
        private final GeneralEnvelope env;

        private Evaluator(PreparedTIN tin) {
            this.tin = tin;
            this.tincrs = tin.getCoordinateReferenceSystem();
            env = new GeneralEnvelope(tincrs);
        }

        public double getEpsilon() {
            return epsilon;
        }

        public void setEpsilon(double epsilon) {
            this.epsilon = epsilon;
        }

        /**
         * Evaluates the TIN at the given position, assumed in the reference system of the TIN.
         *
         * @param dp position to evaluate
         * @return point on the TIN at the given position, or empty if outside of the TIN
         */
        public Optional<Point> evaluate(Vector<?> dp) throws CannotEvaluateException {
            return evaluate(null, dp);
        }

        /**
         * Evaluates the TIN at the given position, transforming it to the reference system of the TIN if needed.
         *
         * @param dpCrs reference system of the position, null if the same as the TIN
         * @param dp position to evaluate
         * @return point on the TIN at the given position, or empty if outside of the TIN
         */
        public Optional<Point> evaluate(final CoordinateReferenceSystem dpCrs, Vector<?> dp) throws CannotEvaluateException {
            final MathTransform transform;
            if (dpCrs == null) {
                //do nothing, we expect the same crs as the surface
                transform = null;
            } else if (dpCrs == lastCrs) {
                transform = lastTransform;
            } else {
                lastCrs = dpCrs;
                if (Geometries.isUndefined(dpCrs)) {
                    //expecting the same crs as the surface, no transform
                    lastTransform = null;
                } else if (CRS.equivalent(tincrs, dpCrs)) {
                    //equivalent crs, no transform
                    lastTransform = null;
                } else {
                    try {
                        lastTransform = CRS.findOperation(dpCrs, tincrs, null).getMathTransform();
                    } catch (FactoryException ex) {
                        throw new CannotEvaluateException(ex.getMessage(), ex);
                    }
                }
                transform = lastTransform;
            }

            if (transform != null) {
                try {
                    dp = dp.copy(DataType.DOUBLE).transform(transform);
                } catch (TransformException ex) {
                    throw new CannotEvaluateException(ex.getMessage(), ex);
                }
            }
            final double px = dp.get(0);
            final double py = dp.get(1);

            //use a local coordinate epsilon if undefined
            double epsilon = this.epsilon;
            if (!Double.isFinite(epsilon)) epsilon = Math.max(Math.ulp(px), Math.ulp(py)) * 10;

            double margin = epsilon;
            env.setRange(0, px - margin, px + margin);
            env.setRange(1, py - margin, py + margin);

            try (final Stream<Triangle> triangles = tin.getPatches(env)) {
                final Iterator<Triangle> iterator = triangles.iterator();
                while (iterator.hasNext()) {
                    final Triangle triangle = iterator.next();
                    final DataPoints points = triangle.getExteriorRing().getDataPoints();
                    final Vector a = points.getPosition(0);
                    final Vector b = points.getPosition(1);
                    final Vector c = points.getPosition(2);
                    final double[] bary = Triangle.getBarycentricValue2D(
                            a.get(0), a.get(1),
                            b.get(0), b.get(1),
                            c.get(0), c.get(1),
                            px, py,
                            epsilon, true);
                    if (bary != null) {
                        return Optional.of(triangle.interpolate(bary));
                    }
                }
            } catch (TransformException e) {
                throw new CannotEvaluateException(e.getMessage(), e);
            }
            return Optional.empty();
        }
    }
}
