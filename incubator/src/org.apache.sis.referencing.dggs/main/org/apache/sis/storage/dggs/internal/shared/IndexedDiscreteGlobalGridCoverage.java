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
package org.apache.sis.storage.dggs.internal.shared;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.measure.IncommensurableException;
import org.opengis.coverage.CannotEvaluateException;
import org.opengis.coverage.PointOutsideCoverageException;
import org.opengis.geometry.DirectPosition;
import org.opengis.referencing.operation.TransformException;
import org.apache.sis.referencing.dggs.DiscreteGlobalGridReferenceSystem;
import org.apache.sis.storage.dggs.DiscreteGlobalGridGeometry;
import org.apache.sis.storage.rs.CodeIterator;


/**
 *
 * @author Johann Sorel (Geomatys)
 */
public abstract class IndexedDiscreteGlobalGridCoverage extends AbstractDiscreteGlobalGridCoverage{

    protected final List<Object> zones;
    protected final Map<Object,Integer> index = new HashMap();

    public IndexedDiscreteGlobalGridCoverage(DiscreteGlobalGridGeometry gridGeometry) {
        super(gridGeometry);
        this.zones = this.gridGeometry.getZoneIds();

        //build an index
        //todo to remove, need something better then a List<Zone>
        for (int i = 0, n = zones.size(); i < n; i++) {
            index.put(zones.get(i), i);
        }
    }

    public List<Object> getZones() {
        return zones;
    }

    public Map<Object, Integer> getIndex() {
        return index;
    }

    @Override
    public Evaluator evaluator() {
        return new Eval();
    }

    private final class Eval implements Evaluator {

        private final DiscreteGlobalGridReferenceSystem.Coder coder;
        private boolean nullIfOutside = false;
        private boolean wraparoundEnabled = false;
        private final CodeIterator iterator;

        public Eval() {
            coder = dggrs.createCoder();
            iterator = createIterator();
            try {
                coder.setPrecisionLevel(IndexedDiscreteGlobalGridCoverage.this.getDomain().getRefinementLevel());
            } catch (IncommensurableException ex) {
                //should not happen since the geometry has been created
                throw new RuntimeException(ex);
            }
        }

        @Override
        public IndexedDiscreteGlobalGridCoverage getCoverage() {
            return IndexedDiscreteGlobalGridCoverage.this;
        }

        @Override
        public boolean isNullIfOutside() {
            return nullIfOutside;
        }

        @Override
        public void setNullIfOutside(boolean flag) {
            this.nullIfOutside = flag;
        }

        @Override
        public boolean isWraparoundEnabled() {
            return wraparoundEnabled;
        }

        @Override
        public void setWraparoundEnabled(boolean allow) {
            this.wraparoundEnabled = allow;
        }

        @Override
        public double[] apply(DirectPosition dp) throws CannotEvaluateException {
            try {
                try {
                    final Object zoneId = coder.encodeIdentifier(dp);
                    final Integer idx = index.get(zoneId);
                    if (idx != null) {
                        iterator.moveTo(new int[]{idx});
                        return iterator.getCell((double[])null);
                    }
                } catch (IllegalArgumentException ex) {
                    //coordinate outside dggrs supported area
                }
            } catch (TransformException ex) {
                throw new CannotEvaluateException(ex.getMessage(), ex);
            }

            if (nullIfOutside) {
                return null;
            } else {
                throw new PointOutsideCoverageException();
            }
        }

    }
}
