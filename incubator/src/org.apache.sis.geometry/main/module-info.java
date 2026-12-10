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

/**
 * Geometries.
 *
 * @author Johann Sorel (Geomatys)
 */
module org.apache.sis.geometry {
    requires esri.geometry.api;     // TODO: remove (this is for tests).
    requires org.apache.sis.feature;
    requires org.apache.sis.util;
    requires org.apache.sis.metadata;
    requires transitive jakarta.xml.bind;
    requires transitive org.apache.sis.storage;


    exports org.apache.sis.images;
    exports org.apache.sis.geometries;
    exports org.apache.sis.geometries.adapter;
    exports org.apache.sis.geometries.cs;
    exports org.apache.sis.geometries.curve;
    exports org.apache.sis.geometries.mesh;
    exports org.apache.sis.geometries.operation;
    exports org.apache.sis.geometries.point;
    exports org.apache.sis.geometries.surface;
    exports org.apache.sis.geometries.solid;
    exports org.apache.sis.geometries.solid.polyhedron;
    exports org.apache.sis.geometries.spherical;
    exports org.apache.sis.geometries.topology;
    exports org.apache.sis.gml;
    exports org.apache.sis.maths;
    exports org.apache.sis.scene;
    exports org.apache.sis.scene.light;
    exports org.apache.sis.scene.material;
    exports org.apache.sis.scene.physics;

    exports org.apache.sis.geometries.internal.shared to
            org.apache.sis.referencing.dggs;

    opens org.apache.sis.geometry.wrapper.sis to org.apache.sis.feature;

    /*
     * Allow JAXB to use reflection for marshalling and
     * unmarshalling Apache SIS objects in XML documents.
     */
    opens org.apache.sis.gml to jakarta.xml.bind;

}
