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
package org.apache.sis.referencing.rs.internal.shared;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.opengis.geometry.DirectPosition;
import org.opengis.referencing.ReferenceSystem;
import org.opengis.referencing.crs.CoordinateReferenceSystem;
import org.opengis.referencing.gazetteer.Location;
import org.opengis.referencing.operation.CoordinateOperation;
import org.opengis.referencing.operation.MathTransform;
import org.opengis.referencing.operation.NoninvertibleTransformException;
import org.opengis.referencing.operation.TransformException;
import org.opengis.util.FactoryException;
import org.apache.sis.geometry.GeneralDirectPosition;
import org.apache.sis.referencing.CRS;
import org.apache.sis.referencing.NamedIdentifier;
import org.apache.sis.referencing.dggs.DiscreteGlobalGridReferenceSystem;
import org.apache.sis.referencing.gazetteer.ReferencingByIdentifiers;
import org.apache.sis.referencing.rs.Code;
import org.apache.sis.referencing.rs.CodeOperation;
import org.apache.sis.referencing.rs.ReferenceSystems;
import org.apache.sis.util.Utilities;
import org.apache.sis.util.iso.Names;

// Specific to the geoapi-3.1 branch:
import org.opengis.referencing.ReferenceIdentifier;


/**
 *
 * @author Johann Sorel (Geomatys)
 */
public final class CodeOperations {

    private CodeOperations(){}

    public static CodeOperation identity(ReferenceSystem sourceRs, ReferenceSystem targetRs) {
        return new Identity(sourceRs, targetRs);
    }

    public static CodeOperation RbiToCrs(ReferencingByIdentifiers.Coder coder) throws FactoryException {
        return new RbiToCrs(coder);
    }

    public static CodeOperation CrsToRbi(ReferencingByIdentifiers.Coder coder) throws FactoryException {
        return new CrsToRbi(coder);
    }

    public static CodeOperation CrsToCrs(CoordinateOperation op) throws FactoryException {
        return new CrsToCrs(op);
    }

    public static CodeOperation concatenate(CodeOperation op1, CodeOperation op2) throws FactoryException {
        if (op1 instanceof Identity) return op2;
        if (op2 instanceof Identity) return op1;
        return new Concatenate(op1, op2);
    }

    public static CodeOperation concatenate(CodeOperation... ops) throws FactoryException {
        if (ops.length == 1) return ops[0];
        CodeOperation cop = concatenate(ops[0], ops[1]);
        for (int i = 2; i < ops.length; i++) {
            cop = concatenate(cop, ops[i]);
        }
        return cop;
    }

    public static CodeOperation compound(CodeOperation op1, CodeOperation op2) throws FactoryException {
        return new Compound(op1, op2, null, null);
    }

    public static CodeOperation compound(CodeOperation... ops) throws FactoryException {
        if (ops.length == 1) return ops[0];
        CodeOperation cop = compound(ops[0], ops[1]);
        for (int i = 2; i < ops.length; i++) {
            cop = new Compound(cop, ops[i], null, null);
        }
        return cop;
    }

    public static CodeOperation reorder(ReferenceSystem sourceRs, ReferenceSystem targetRs, int[] targetMapping) {
        return new Reorder(sourceRs, targetRs, targetMapping);
    }

    public static final class Identity implements CodeOperation {

        private final ReferenceSystem sourceRs;
        private final ReferenceSystem targetRs;

        public Identity(ReferenceSystem sourceRs, ReferenceSystem targetRs) {
            this.sourceRs = sourceRs;
            this.targetRs = targetRs;
        }

        @Override
        public ReferenceSystem getSourceRS() {
            return sourceRs;
        }

        @Override
        public ReferenceSystem getTargetRS() {
            return targetRs;
        }

        @Override
        public CodeOperation inverse() throws NoninvertibleTransformException {
            return new Identity(targetRs, sourceRs);
        }

        @Override
        public Code transform(Code source, Code target) throws TransformException {
            if (target == null) return new Code(targetRs, source.getOrdinates());
            target.setOrdinates(source.getOrdinates());
            return target;
        }

        @Override
        public void transform(Code[] source, int soffset, Code[] target, int toffset, int nb) throws TransformException {
            for (int i = 0; i < nb; i++) {
                target[toffset+i] = transform(source[soffset+i], target[toffset+i]);
            }
        }

        @Override
        public ReferenceIdentifier getName() {
            return new NamedIdentifier(Names.createLocalName(null, null, "Identity"));
        }

        @Override
        public String toString() {
            return "Identity";
        }

    }

    public static final class Reorder implements CodeOperation {

        private final ReferenceSystem sourceRs;
        private final ReferenceSystem targetRs;
        /**
         * For each target component, the index of the source component.
         */
        private final int[] targetMapping;
        /**
         * For each source component, the offset of its first ordinate.
         */
        private final int[] componentOffsets;
        /**
         * For each source component, the number of ordinates.
         */
        private final int[] componentDimensions;
        private final int dimRes;

        public Reorder(ReferenceSystem sourceRs, ReferenceSystem targetRs, int[] targetMapping) {
            this.sourceRs = sourceRs;
            this.targetRs = targetRs;
            this.targetMapping = targetMapping;

            //same decomposition as ReferenceSystems.findOperation
            final List<ReferenceSystem> components = ReferenceSystems.getSingleComponents(sourceRs, false);
            componentOffsets = new int[components.size()];
            componentDimensions = new int[components.size()];
            int offset = 0;
            for (int i = 0; i < componentOffsets.length; i++) {
                componentOffsets[i] = offset;
                componentDimensions[i] = ReferenceSystems.getDimension(components.get(i));
                offset += componentDimensions[i];
            }
            int dim = 0;
            for (int k : targetMapping) {
                dim += componentDimensions[k];
            }
            dimRes = dim;
        }

        @Override
        public ReferenceSystem getSourceRS() {
            return sourceRs;
        }

        @Override
        public ReferenceSystem getTargetRS() {
            return targetRs;
        }

        public int[] getTargetMapping() {
            return targetMapping.clone();
        }

        @Override
        public CodeOperation inverse() throws NoninvertibleTransformException {
            if (targetMapping.length != componentOffsets.length) {
                throw new NoninvertibleTransformException();
            }
            final int[] inv = new int[targetMapping.length];
            for (int i = 0; i < targetMapping.length; i++) {
                inv[targetMapping[i]] = i;
            }
            return new Reorder(targetRs, sourceRs, inv);
        }

        @Override
        public Code transform(Code source, Code target) throws TransformException {
            final Object[] ordinates = source.getOrdinates();
            final Object[] result = new Object[dimRes];
            int k = 0;
            for (int c : targetMapping) {
                System.arraycopy(ordinates, componentOffsets[c], result, k, componentDimensions[c]);
                k += componentDimensions[c];
            }
            if (target == null) return new Code(targetRs, result);
            target.setOrdinates(result);
            return target;
        }

        @Override
        public void transform(Code[] source, int soffset, Code[] target, int toffset, int nb) throws TransformException {
            for (int i = 0; i < nb; i++) {
                target[toffset+i] = transform(source[soffset+i], target[toffset+i]);
            }
        }

        @Override
        public ReferenceIdentifier getName() {
            return new NamedIdentifier(Names.createLocalName(null, null, "Reorder"));
        }

        @Override
        public String toString() {
            return "Reorder \n  targetMapping : "+ Arrays.toString(targetMapping);
        }
    }

    public static final class RbiToCrs implements CodeOperation {

        private final ReferencingByIdentifiers.Coder coder;
        private final CoordinateReferenceSystem leaningCrs;

        /**
         * Transforms from the CRS of the decoded positions to the leaning CRS, created when first needed.
         */
        private final Map<CoordinateReferenceSystem, MathTransform> toLeaningTransforms = new ConcurrentHashMap<>();

        public RbiToCrs(ReferencingByIdentifiers.Coder coder, CoordinateReferenceSystem leaningCrs) {
            this.coder = coder;
            this.leaningCrs = leaningCrs;
        }

        public RbiToCrs(ReferencingByIdentifiers.Coder coder) throws FactoryException {
            this(coder, ReferenceSystems.getLeaningCRS(coder.getReferenceSystem()));
        }

        @Override
        public ReferenceSystem getSourceRS() {
            return coder.getReferenceSystem();
        }

        @Override
        public ReferenceSystem getTargetRS() {
            return leaningCrs;
        }

        @Override
        public CodeOperation inverse() throws NoninvertibleTransformException {
            return new CrsToRbi(leaningCrs, coder);
        }

        /**
         * Decodes the identifier and returns the location position, as one ordinate per axis of the leaning CRS.
         * Identifiers of discrete global grids may be in any type accepted by their hierarchy.
         */
        @Override
        public Code transform(Code source, Code target) throws TransformException {
            final Object identifier = source.getOrdinate(0);
            final Location location = (coder instanceof DiscreteGlobalGridReferenceSystem.Coder dggs)
                    ? dggs.decode(identifier) : coder.decode(identifier.toString());
            final double[] coordinates = toLeaningCrs(location.getPosition());
            if (target == null) target = new Code(leaningCrs);
            for (int i = 0; i < coordinates.length; i++) {
                target.setOrdinate(i, coordinates[i]);
            }
            return target;
        }

        /**
         * Returns the coordinates of the given position in the leaning CRS.
         * Positions may be in another CRS, for example UTM zones for the Military Grid Reference System.
         */
        private double[] toLeaningCrs(final DirectPosition position) throws TransformException {
            final CoordinateReferenceSystem crs = position.getCoordinateReferenceSystem();
            if (crs == null || Utilities.equalsIgnoreMetadata(crs, leaningCrs)) {
                return position.getCoordinates();
            }
            MathTransform toLeaning = toLeaningTransforms.get(crs);
            if (toLeaning == null) {
                try {
                    toLeaning = CRS.findOperation(crs, leaningCrs, null).getMathTransform();
                } catch (FactoryException ex) {
                    throw new TransformException(ex.getMessage(), ex);
                }
                toLeaningTransforms.put(crs, toLeaning);
            }
            return toLeaning.transform(position, null).getCoordinates();
        }

        @Override
        public void transform(Code[] source, int soffset, Code[] target, int toffset, int nb) throws TransformException {
            for (int i = 0; i < nb; i++) {
                target[toffset+i] = transform(source[soffset+i], target[toffset+i]);
            }
        }

        @Override
        public ReferenceIdentifier getName() {
            return new NamedIdentifier(Names.createLocalName(null, null, getSourceRS().getName().getCode() + " to " + leaningCrs.getName().toString()));
        }

        @Override
        public String toString() {
            return "ReferenceByIdentifiers to leaning CRS"
                    + "\n  Source : " + getSourceRS().toString().replaceAll("\n", "\n    ")
                    + "\n  Target : " + getTargetRS().toString().replaceAll("\n", "\n    ");
        }
    }

    public static final class CrsToCrs implements CodeOperation {

        private final CoordinateReferenceSystem sourceCrs;
        private final CoordinateReferenceSystem targetCrs;
        private final MathTransform transform;

        public CrsToCrs(CoordinateOperation op) {
            this(op.getSourceCRS(), op.getTargetCRS(), op.getMathTransform());
        }

        private CrsToCrs(CoordinateReferenceSystem sourceCrs, CoordinateReferenceSystem targetCrs, MathTransform transform) {
            this.sourceCrs = sourceCrs;
            this.targetCrs = targetCrs;
            this.transform = transform;
        }

        @Override
        public ReferenceSystem getSourceRS() {
            return sourceCrs;
        }

        @Override
        public ReferenceSystem getTargetRS() {
            return targetCrs;
        }

        @Override
        public CodeOperation inverse() throws NoninvertibleTransformException {
            return new CrsToCrs(targetCrs, sourceCrs, transform.inverse());
        }

        /**
         * Transforms the coordinates, given as one ordinate per axis.
         */
        @Override
        public Code transform(Code source, Code target) throws TransformException {
            final int sourceDimension = transform.getSourceDimensions();
            final int targetDimension = transform.getTargetDimensions();
            final double[] coordinates = new double[Math.max(sourceDimension, targetDimension)];
            for (int i = 0; i < sourceDimension; i++) {
                coordinates[i] = ((Number) source.getOrdinate(i)).doubleValue();
            }
            transform.transform(coordinates, 0, coordinates, 0, 1);
            if (target == null) target = new Code(targetCrs);
            for (int i = 0; i < targetDimension; i++) {
                target.setOrdinate(i, coordinates[i]);
            }
            return target;
        }

        @Override
        public void transform(Code[] source, int soffset, Code[] target, int toffset, int nb) throws TransformException {
            for (int i = 0; i < nb; i++) {
                target[toffset+i] = transform(source[soffset+i], target[toffset+i]);
            }
        }

        @Override
        public ReferenceIdentifier getName() {
            return new NamedIdentifier(Names.createLocalName(null, null, getSourceRS().getName().toString() + " to " + getTargetRS().getName().getCode()));
        }

        @Override
        public String toString() {
            return "Crs to CRS"
                    + "\n  Source : " + getSourceRS().toString().replaceAll("\n", "\n    ")
                    + "\n  Target : " + getTargetRS().toString().replaceAll("\n", "\n    ");
        }
    }

    public static final class CrsToRbi implements CodeOperation {

        private final ReferencingByIdentifiers.Coder coder;
        private final CoordinateReferenceSystem leaningCrs;

        public CrsToRbi(ReferencingByIdentifiers.Coder coder) throws FactoryException {
            this(ReferenceSystems.getLeaningCRS(coder.getReferenceSystem()), coder);
        }

        public CrsToRbi(CoordinateReferenceSystem leaningCrs, ReferencingByIdentifiers.Coder coder) {
            this.leaningCrs = leaningCrs;
            this.coder = coder;
        }

        @Override
        public ReferenceSystem getSourceRS() {
            return leaningCrs;
        }

        @Override
        public ReferenceSystem getTargetRS() {
            return coder.getReferenceSystem();
        }

        @Override
        public CodeOperation inverse() throws NoninvertibleTransformException {
            return new RbiToCrs(coder, leaningCrs);
        }

        /**
         * Encodes the coordinates, given as one ordinate per axis of the leaning CRS.
         * Discrete global grids give zone identifiers in their native type, other systems give text.
         */
        @Override
        public Code transform(Code source, Code target) throws TransformException {
            final GeneralDirectPosition position = new GeneralDirectPosition(leaningCrs);
            for (int i = 0; i < position.getDimension(); i++) {
                position.setCoordinate(i, ((Number) source.getOrdinate(i)).doubleValue());
            }
            final Object identifier = (coder instanceof DiscreteGlobalGridReferenceSystem.Coder dggs)
                    ? dggs.encodeIdentifier(position) : coder.encode(position);
            if (target == null) target = new Code(coder.getReferenceSystem());
            target.setOrdinate(0, identifier);
            return target;
        }

        @Override
        public void transform(Code[] source, int soffset, Code[] target, int toffset, int nb) throws TransformException {
            for (int i = 0; i < nb; i++) {
                target[toffset+i] = transform(source[soffset+i], target[toffset+i]);
            }
        }

        @Override
        public ReferenceIdentifier getName() {
            return new NamedIdentifier(Names.createLocalName(null, null, leaningCrs.getName().toString() + " to " + getTargetRS().getName().getCode()));
        }

        @Override
        public String toString() {
            return "Leaning CRS to ReferenceByIdentifiers "
                    + "\n  Source : " + getSourceRS().toString().replaceAll("\n", "\n    ")
                    + "\n  Target : " + getTargetRS().toString().replaceAll("\n", "\n    ");
        }
    }

    public static final class Concatenate implements CodeOperation {

        private final CodeOperation op1;
        private final CodeOperation op2;

        public Concatenate(CodeOperation op1, CodeOperation op2) {
            this.op1 = op1;
            this.op2 = op2;
        }

        @Override
        public ReferenceSystem getSourceRS() {
            return op1.getSourceRS();
        }

        @Override
        public ReferenceSystem getTargetRS() {
            return op2.getTargetRS();
        }

        public CodeOperation getOperation1() {
            return op1;
        }

        public CodeOperation getOperation2() {
            return op2;
        }

        @Override
        public CodeOperation inverse() throws NoninvertibleTransformException {
            return new Concatenate(op2.inverse(), op1.inverse());
        }

        @Override
        public Code transform(Code source, Code target) throws TransformException {
            final Code r = op1.transform(source, null);
            return op2.transform(r, target);
        }

        @Override
        public void transform(Code[] source, int soffset, Code[] target, int toffset, int nb) throws TransformException {
            for (int i = 0; i < nb; i++) {
                target[toffset+i] = transform(source[soffset+i], target[toffset+i]);
            }
        }

        @Override
        public ReferenceIdentifier getName() {
            return new NamedIdentifier(Names.createLocalName(null, null, "Concatenate"));
        }

        @Override
        public String toString() {
            return "Concatenate "
                    + "\n  First : " + op1.toString().replaceAll("\n", "\n    ")
                    + "\n  Second : " + op2.toString().replaceAll("\n", "\n    ");
        }
    }

    public static final class Compound implements CodeOperation {

        private final ReferenceSystem sourceRS;
        private final ReferenceSystem targetRS;
        private final CodeOperation op1;
        private final CodeOperation op2;
        private final int dim1;
        private final int dim2;
        private final int dimRes;

        public Compound(CodeOperation op1, CodeOperation op2, ReferenceSystem sourceRS, ReferenceSystem targetRS) {
            this.sourceRS = sourceRS == null ? ReferenceSystems.createCompound(op1.getSourceRS(), op2.getSourceRS()) : sourceRS;
            this.targetRS = targetRS == null ? ReferenceSystems.createCompound(op1.getTargetRS(), op2.getTargetRS()) : targetRS;
            this.op1 = op1;
            this.op2 = op2;
            this.dim1 = ReferenceSystems.getDimension(op1.getSourceRS());
            this.dim2 = ReferenceSystems.getDimension(op2.getSourceRS());
            this.dimRes = ReferenceSystems.getDimension(this.targetRS);
        }

        @Override
        public ReferenceSystem getSourceRS() {
            return sourceRS;
        }

        @Override
        public ReferenceSystem getTargetRS() {
            return targetRS;
        }

        public CodeOperation getOperation1() {
            return op1;
        }

        public CodeOperation getOperation2() {
            return op2;
        }

        @Override
        public CodeOperation inverse() throws NoninvertibleTransformException {
            return new Compound(op1.inverse(), op2.inverse(), targetRS, sourceRS);
        }

        @Override
        public Code transform(Code source, Code target) throws TransformException {
            final Object[] ordinates = source.getOrdinates();
            final Code s1 = new Code(op1.getSourceRS(), Arrays.copyOfRange(ordinates, 0, dim1));
            final Code s2 = new Code(op2.getSourceRS(), Arrays.copyOfRange(ordinates, dim1, dim1+dim2));
            final Code r1 = op1.transform(s1, null);
            final Code r2 = op2.transform(s2, null);
            if (target == null) target = new Code(targetRS, new Object[dimRes]);
            int k = 0;
            for (int i = 0, n = r1.getDimension(); i < n; i++) {
                target.setOrdinate(k++, r1.getOrdinate(i));
            }
            for (int i = 0, n = r2.getDimension(); i < n; i++) {
                target.setOrdinate(k++, r2.getOrdinate(i));
            }
            return target;
        }

        @Override
        public void transform(Code[] source, int soffset, Code[] target, int toffset, int nb) throws TransformException {
            for (int i = 0; i < nb; i++) {
                target[toffset+i] = transform(source[soffset+i], target[toffset+i]);
            }
        }

        @Override
        public ReferenceIdentifier getName() {
            return new NamedIdentifier(Names.createLocalName(null, null, "Compound"));
        }

        @Override
        public String toString() {
            return "Compound "
                    + "\n  First : " + op1.toString().replaceAll("\n", "\n    ")
                    + "\n  Second : " + op2.toString().replaceAll("\n", "\n    ");
        }
    }
}
