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
package org.apache.sis.storage.geojson.binding;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import org.opengis.metadata.extent.TemporalExtent;
import org.apache.sis.metadata.iso.extent.DefaultTemporalExtent;
import org.apache.sis.storage.json.DataTransferObject;


/**
 * Binding of the {@code EX_TemporalExtent} type, an extension to the ISO 19115-4 Core profile.
 *
 * <p>The {@code extent} property uses the {@code JSONMDInstantOrInterval} mapping of {@code TM_Primitive}.
 *
 * @author Johann Sorel (Geomatys)
 * @see "ISO-19115-4:2026 section 5.1.5"
 */
@JsonPropertyOrder({
    JSONMDTemporalExtent.PROPERTY_EXTENT
})
public final class JSONMDTemporalExtent extends DataTransferObject {

    public static final String PROPERTY_EXTENT = "extent";

    @JsonProperty(PROPERTY_EXTENT)
    private JSONMDInstantOrInterval extent;

    public JSONMDTemporalExtent() {
    }

    public JSONMDTemporalExtent(final TemporalExtent source, final JSONMDEncoder encoder) {
        extent = encoder.time(source.getExtent());
    }

    public JSONMDInstantOrInterval getExtent() {
        return extent;
    }

    public void setExtent(final JSONMDInstantOrInterval extent) {
        this.extent = extent;
    }

    public DefaultTemporalExtent toMetadata(final JSONMDDecoder decoder) {
        final DefaultTemporalExtent target = new DefaultTemporalExtent();
        if (extent != null) {
            target.setExtent(extent.toTemporal());
        }
        return target;
    }
}
