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
 * Jackson bindings of GeoJSON (<a href="https://datatracker.ietf.org/doc/html/rfc7946">RFC 7946</a>) objects.
 *
 * <p>The GeoJSON bindings have been extended with:
 * <ul>
 *   <li><a href="https://ogcapi.ogc.org/features/">OGC API - Features</a> members,</li>
 *   <li><a href="https://docs.ogc.org/is/21-045r1/21-045r1.html">OGC JSON-FG 1.0.0 (21-045r1)</a> members and geometry types.</li>
 * </ul>
 *
 * <h2>ISO/TR 19115-4 metadata</h2>
 * {@link JSONMDWriter} and {@link JSONMDReader} convert SIS metadata to and from the ISO/TR 19115-4
 * {@code mdj.json} and {@code dqc.json} JSON objects, used as {@code properties} of metadata records.
 * There is no binding class per metadata type: the properties are found by reflection with
 * {@link org.apache.sis.metadata.MetadataStandard#ISO_19115} and mapped following the OGC UML to JSON encoding rules:
 * <ul>
 *   <li>a property is a JSON member named by the UML identifier of the property,</li>
 *   <li>a metadata object (data type or classifier) is a JSON object,</li>
 *   <li>a code list value is the code name, other values are JSON strings, numbers or booleans,</li>
 *   <li>a collection is a JSON array,</li>
 *   <li>the type of polymorphic objects is given by a {@code type} member.</li>
 * </ul>
 *
 * <p>All non-empty SIS properties are encoded, including the properties outside the ISO 19115-4 Core profile.
 * The exceptions of the ISO 19115-4 encoding (e.g. dates and telephones keyed by type,
 * a single {@code identificationInfo}, renamed properties) are listed in package-private classes.
 *
 * <p>Limitations:
 * <ul>
 *   <li>only one {@code identificationInfo} is encoded,</li>
 *   <li>only one date per date type ({@code CI_Date}) and one number per telephone type ({@code CI_Telephone}) are encoded,</li>
 *   <li>texts are encoded in a single locale,</li>
 *   <li>{@code MD_ReferenceSystem.coordinateEpoch}, {@code QualityEvaluationReportInformation.elementReport} and
 *       {@code qualityEvaluationReportDetails}, and the evaluation method {@code name} are not supported,</li>
 *   <li>the reference system type is lost when the reference system cannot be resolved from its URI,</li>
 *   <li>values of types without JSON encoding (e.g. geometries) are skipped with a warning.</li>
 * </ul>
 *
 * @author Johann Sorel (Geomatys)
 * @see "ISO-19115-4:2026 section 5.1"
 * @see "OGC 24-017r1 section 7.3"
 * @see <a href="https://schemas.isotc211.org/json/19115/-4/mdj/1.0.0/mdj.json">mdj.json</a>
 * @see <a href="https://schemas.isotc211.org/json/19157/-1/dqc/1.0.0/dqc.json">dqc.json</a>
 */
package org.apache.sis.storage.geojson.binding;
