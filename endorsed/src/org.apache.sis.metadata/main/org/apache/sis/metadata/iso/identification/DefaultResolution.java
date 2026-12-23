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

import java.util.Arrays;
import jakarta.xml.bind.annotation.XmlType;
import jakarta.xml.bind.annotation.XmlElement;
import jakarta.xml.bind.annotation.XmlRootElement;
import jakarta.xml.bind.annotation.adapters.XmlJavaTypeAdapter;
import javax.measure.Unit;
import javax.measure.Quantity;
import javax.measure.UnitConverter;
import javax.measure.quantity.Angle;
import javax.measure.quantity.Length;
import org.opengis.util.InternationalString;
import org.opengis.metadata.identification.RepresentativeFraction;
import org.opengis.metadata.identification.Resolution;
import org.opengis.referencing.cs.AxisDirection;
import org.opengis.referencing.cs.CoordinateSystem;
import org.opengis.referencing.cs.CoordinateSystemAxis;
import org.apache.sis.xml.bind.base.Context;
import org.apache.sis.xml.bind.gco.GO_Distance;
import org.apache.sis.xml.bind.gco.GO_Real;
import org.apache.sis.xml.bind.gco.InternationalStringAdapter;
import org.apache.sis.metadata.internal.shared.ReferencingServices;
import org.apache.sis.metadata.iso.ISOMetadata;
import org.apache.sis.measure.Units;
import org.apache.sis.measure.Quantities;
import org.apache.sis.measure.ValueRange;
import org.apache.sis.util.ArraysExt;
import org.apache.sis.util.resources.Messages;
import static org.apache.sis.metadata.internal.shared.ImplementationHelper.ensurePositive;

// Specific to the main branch:
import org.opengis.annotation.UML;
import static org.opengis.annotation.Obligation.CONDITIONAL;
import static org.opengis.annotation.Specification.ISO_19115;


/**
 * Level of detail expressed as a scale factor or a ground distance.
 * The following properties are mandatory or conditional (i.e. mandatory under some circumstances)
 * in a well-formed metadata according ISO 19115:
 *
 * <div class="preformat">{@code MD_Resolution}
 * {@code   ├─angularDistance……} Angular sampling measure.
 * {@code   ├─distance………………………} Ground sample distance.
 * {@code   ├─equivalentScale……} Level of detail expressed as the scale of a comparable hardcopy map or chart.
 * {@code   │   └─denominator……} The number below the line in a vulgar fraction.
 * {@code   ├─levelOfDetail…………} Brief textual description of the spatial resolution of the resource.
 * {@code   └─vertical………………………} Vertical sampling distance.</div>
 *
 * ISO 19115 defines {@code Resolution} as an <i>union</i> (in the C/C++ sense):
 * only one of the properties in this class can be set to a non-empty value.
 * Setting any property to a non-empty value discard all the other ones.
 * See the {@linkplain #DefaultResolution(Resolution) constructor javadoc}
 * for information about which property has precedence on copy operations.
 *
 * <h2>Limitations</h2>
 * <ul>
 *   <li>Instances of this class are not synchronized for multi-threading.
 *       Synchronization, if needed, is caller's responsibility.</li>
 *   <li>Serialized objects of this class are not guaranteed to be compatible with future Apache SIS releases.
 *       Serialization support is appropriate for short term storage or RMI between applications running the
 *       same version of Apache SIS. For long term storage, use {@link org.apache.sis.xml.XML} instead.</li>
 * </ul>
 *
 * @author  Martin Desruisseaux (IRD, Geomatys)
 * @author  Touraïvane (IRD)
 * @author  Cédric Briançon (Geomatys)
 * @author  Cullen Rombach (Image Matters)
 * @version 1.8
 *
 * @see AbstractIdentification#getSpatialResolutions()
 * @see AbstractIdentification#getTemporalResolutions()
 *
 * @since SIS 0.3
 */
@XmlType(name = "MD_Resolution_Type") // No need for propOrder since this structure is a union (see javadoc).
@XmlRootElement(name = "MD_Resolution")
public class DefaultResolution extends ISOMetadata implements Resolution {
    /**
     * Serial number for compatibility with different versions.
     */
    private static final long serialVersionUID = 7829032206164823191L;

    /**
     * Enumeration of possible values for {@link #property}.
     * Smallest values have precedence in {@link #DefaultResolution(Resolution)} constructor.
     */
    private static final byte SCALE=1, DISTANCE=2, VERTICAL=3, ANGULAR=4, TEXT=5;

    /**
     * The names of the mutually exclusive properties.
     * The index of each name shall be the value of the above {@code byte} constants minus one.
     */
    private static final String[] NAMES = {
        "equivalentScale",
        "distance",
        "vertical",
        "angularDistance",
        "levelOfDetail"
    };

    /**
     * The names of the setter methods, for logging purpose only.
     */
    private static final String[] SETTERS = {
        "setEquivalentScale",
        "setDistance",
        "setVertical",
        "setAngularDistance",
        "setLevelOfDetail"
    };

    /**
     * Specifies which property is set, or 0 if none.
     */
    private byte property;

    /**
     * Either the scale as a {@link RepresentativeFraction} instance, the distance, the angle,
     * or the level of details as an {@link InternationalString} instance.
     */
    @SuppressWarnings("serial")         // Not statically typed as Serializable.
    private Object value;

    /**
     * Constructs an initially empty resolution.
     */
    public DefaultResolution() {
    }

    /**
     * Creates a new resolution initialized to the given scale.
     *
     * @param  scale  the scale, or {@code null} if none.
     *
     * @since SIS 0.4
     */
    public DefaultResolution(final RepresentativeFraction scale) {
        if (scale != null) {
            value = scale;
            property = SCALE;
        }
    }

    /**
     * Constructs a new instance initialized with the values from the specified metadata object.
     * This is a <em>shallow</em> copy constructor, because the other metadata contained in the
     * given object are not recursively copied.
     *
     * <p>If more than one of the {@linkplain #getEquivalentScale() equivalent scale},
     * {@linkplain #getDistance() distance}, {@linkplain #getVertical() vertical},
     * {@linkplain #getAngularDistance() angular distance} and {@linkplain #getLevelOfDetail() level of detail}
     * are specified, then the first of those values is taken and the other values are silently discarded.</p>
     *
     * <h4>Note on properties validation</h4>
     * This constructor does not verify the property values of the given metadata (e.g. whether it contains
     * unexpected negative values). This is because invalid metadata exist in practice, and verifying their
     * validity in this copy constructor is often too late. Note that this is not the only hole, as invalid
     * metadata instances can also be obtained by unmarshalling an invalid XML document.
     *
     * @param  object  the metadata to copy values from, or {@code null} if none.
     *
     * @see #castOrCopy(Resolution)
     */
    public DefaultResolution(final Resolution object) {
        super(object);
        if (object != null) {
            for (byte p=1; ; p++) {   // Valid values start at 1, no matter what this value is.
                Object c = null;
                switch (p) {
                    case SCALE:    c = object.getEquivalentScale(); break;
                    case DISTANCE: c = object.getDistance(); break;
                    case VERTICAL: if (c instanceof DefaultResolution) c = ((DefaultResolution) object).getVertical(); break;
                    case ANGULAR:  if (c instanceof DefaultResolution) c = ((DefaultResolution) object).getAngularDistance(); break;
                    case TEXT:     if (c instanceof DefaultResolution) c = ((DefaultResolution) object).getLevelOfDetail(); break;
                    default: return;
                }
                if (c != null) {
                    property = p;
                    value = c;
                    break;
                }
            }
        }
    }

    /**
     * Returns a SIS metadata implementation with the values of the given arbitrary implementation.
     * This method performs the first applicable action in the following choices:
     *
     * <ul>
     *   <li>If the given object is {@code null}, then this method returns {@code null}.</li>
     *   <li>Otherwise if the given object is already an instance of
     *       {@code DefaultResolution}, then it is returned unchanged.</li>
     *   <li>Otherwise a new {@code DefaultResolution} instance is created using the
     *       {@linkplain #DefaultResolution(Resolution) copy constructor} and returned.
     *       Note that this is a <em>shallow</em> copy operation, because the other
     *       metadata contained in the given object are not recursively copied.</li>
     * </ul>
     *
     * @param  object  the object to get as a SIS implementation, or {@code null} if none.
     * @return a SIS implementation containing the values of the given object (may be the
     *         given object itself), or {@code null} if the argument was null.
     */
    public static DefaultResolution castOrCopy(final Resolution object) {
        if (object == null || object instanceof DefaultResolution) {
            return (DefaultResolution) object;
        }
        return new DefaultResolution(object);
    }

    /**
     * Returns the specified resolutions as metadata objects.
     * The elements in the {@code resolutions} array shall be in the same order as the coordinate system axes.
     * The unit of measurement of each resolution is given by the coordinate system axis at the same index.
     * Whether the resolution is horizontal or vertical is determined by the axis direction.
     * Unrecognized axis directions or units are ignored.
     *
     * <p>Negative or NaN resolution values are ignored. If the {@code resolutions} array is longer or shorter
     * than the number of dimensions of the coordinate system, extraneous or missing resolutions are ignored.
     * If one of the given argument is {@code null}, this method returns an empty array.
     * The returned dimensions are {@linkplain State#EDITABLE editable}.</p>
     *
     * @param  resolutions  the resolutions to return as metadata objects, or {@code null} if none.
     * @param  cs  the coordinate system in which the resolutions are expressed, or {@code null} if none.
     * @return the given resolutions as metadata objects. The array length can be between 0 and 3 inclusive.
     *
     * @since SIS 1.8
     */
    @SuppressWarnings("unchecked")
    public static DefaultResolution[] ofValues(final double[] resolutions, final CoordinateSystem cs) {
        if (resolutions == null || cs == null) {
            return new DefaultResolution[0];
        }
        final var result = new DefaultResolution[3];  // Length determined by `index` in this method body.
        for (int i = Math.min(resolutions.length, cs.getDimension()); --i >= 0;) {
            final double r = resolutions[i];
            if (r >= 0) {
                final CoordinateSystemAxis axis = cs.getAxis(i);
                final AxisDirection dir = axis.getDirection();
                byte property;
                int index;
                if (ReferencingServices.isCompass(dir)) {
                    property = DISTANCE;
                    index = 1;
                } else if (ReferencingServices.isVertical(dir)) {
                    property = VERTICAL;
                    index = 2;
                } else {
                    continue;
                }
                final Quantity<?> value = Quantities.create(resolutions[i], axis.getUnit());
                if (!(value instanceof Length)) {
                    if (property == DISTANCE && value instanceof Angle) {
                        property = ANGULAR;
                        index = 0;
                    } else {
                        continue;
                    }
                }
                DefaultResolution t = result[index];
                if (t == null) {
                    result[index] = t = new DefaultResolution();
                }
                // Above checks ensured that the parameterized types are consistent.
                t.value = Quantities.max((Quantity) t.value, (Quantity) value);
                t.property = property;
            }
        }
        // Specific to GeoAPI 3.0/3.1 for compatibility reason:
        final DefaultResolution r = result[1];  // The `DISTANCE` property.
        if (r != null) {
            r.value = ((Length) r.value).to(Units.METRE).getValue().doubleValue();
        }
        return ArraysExt.resize(result, ArraysExt.removeNulls(result));
    }

    /**
     * Returns the specified resolutions as numerical values in the units of the given coordinate system.
     * Each returned resolution is in the unit of measurement given by the coordinate system axis at the same index.
     * If a resolution cannot be found, the corresponding element in the returned array is {@link Double#NaN}.
     *
     * @param  resolutions  the resolutions to return as numerical values, or {@code null} if none.
     * @param  cs  the coordinate system in which the resolutions will be expressed, or {@code null} if none.
     * @return the given resolutions as numerical values, or an empty array if the coordinate system is null.
     *
     * @since SIS 1.8
     */
    public static double[] toValues(final Resolution[] resolutions, final CoordinateSystem cs) {
        if (cs == null) {
            return ArraysExt.EMPTY_DOUBLE;
        }
        final var result = new double[cs.getDimension()];
        Arrays.fill(result, Double.NaN);
        if (resolutions != null) {
            for (final Resolution r : resolutions) {
                if (r != null) {
                    for (int i=0; i<result.length; i++) {
                        if (Double.isNaN(result[i])) {
                            final CoordinateSystemAxis axis = cs.getAxis(i);
                            final AxisDirection dir = axis.getDirection();
                            final Unit<?> unit = axis.getUnit();
                            final Quantity<?> value;
                            if (ReferencingServices.isCompass(dir)) {
                                if (Units.isAngular(unit)) {
                                    if (r instanceof DefaultResolution) {  // Constraint removed on `geoapi-3.1`.
                                        value = ((DefaultResolution) r).getAngularDistance();
                                    } else {
                                        continue;
                                    }
                                } else if (Units.isLinear(unit)) {
                                    value = Quantities.create(r.getDistance(), Units.METRE);
                                } else {
                                    continue;
                                }
                            } else if (ReferencingServices.isVertical(dir) && Units.isLinear(unit)) {
                                if (r instanceof DefaultResolution) {  // Constraint removed on `geoapi-3.1`.
                                    value = ((DefaultResolution) r).getVertical();
                                } else {
                                    continue;
                                }
                            } else {
                                continue;
                            }
                            if (value != null) {
                                // Unit compatibility has been verified by `Units.isLinear(…)` or `Units.isAngular(…)`.
                                @SuppressWarnings("unchecked")
                                final UnitConverter c = value.getUnit().getConverterTo((Unit) unit);
                                result[i] = c.convert(value.getValue().doubleValue());
                            }
                        }
                    }
                }
            }
        }
        return result;
    }

    /**
     * Sets the properties identified by the {@code code} argument, if non-null.
     * This discards any other properties.
     *
     * @param  code      the property which is going to be set.
     * @param  newValue  the new value.
     */
    private void setProperty(final byte code, final Object newValue) {
        checkWritePermission(value);
        if (value != null && property != code) {
            if (newValue == null) {
                return;                                     // Do not erase the other property.
            }
            Context.warningOccured(Context.current(), DefaultResolution.class, SETTERS[code-1],
                    Messages.class, Messages.Keys.DiscardedExclusiveProperty_2, NAMES[property-1], NAMES[code-1]);
        }
        value = newValue;
        property = code;
    }

    /**
     * Returns the level of detail expressed as the scale of a comparable hardcopy map or chart.
     *
     * @return level of detail expressed as the scale of a comparable hardcopy, or {@code null}.
     */
    @Override
    @XmlElement(name = "equivalentScale")
    public RepresentativeFraction getEquivalentScale()  {
        return (property == SCALE) ? (RepresentativeFraction) value : null;
    }

    /**
     * Sets the level of detail expressed as the scale of a comparable hardcopy map or chart.
     * If the {@code newValue} is non-null, this method discards all other properties.
     *
     * @param  newValue  the new equivalent scale.
     */
    public void setEquivalentScale(final RepresentativeFraction newValue) {
        setProperty(SCALE, newValue);
    }

    /**
     * Returns the ground sample distance.
     *
     * <div class="warning"><b>Upcoming API change</b><br>
     * {@code Double} may be replaced by {@link Length} in GeoAPI 4.0.
     * </div>
     *
     * @return the ground sample distance, or {@code null}.
     */
    @Override
    @XmlElement(name = "distance")
    @XmlJavaTypeAdapter(GO_Distance.class)
    @ValueRange(minimum=0, isMinIncluded=false)
    public Double getDistance() {
        return (property == DISTANCE) ? (Double) value : null;
    }

    /**
     * Sets the ground sample distance.
     * If the {@code newValue} is non-null, this method discards all other properties.
     *
     * <div class="warning"><b>Upcoming API change</b><br>
     * {@code Double} may be replaced by {@link Length} in GeoAPI 4.0.
     * </div>
     *
     * @param  newValue  the new distance, or {@code null}.
     * @throws IllegalArgumentException if the given value is NaN, zero or negative.
     */
    public void setDistance(final Double newValue) {
        if (ensurePositive(DefaultResolution.class, "distance", true, newValue)) {
            setProperty(DISTANCE, newValue);
        }
    }

    /**
     * Returns the vertical sampling distance.
     *
     * @return the vertical sampling distance, or {@code null}.
     *
     * @since SIS 0.5
     */
    @UML(identifier="vertical", obligation=CONDITIONAL, specification=ISO_19115)
    @ValueRange(minimum=0, isMinIncluded=false)
    public Length getVertical() {
        return (property == VERTICAL) ? (Length) value : null;
    }

    /**
     * Sets the vertical sampling distance.
     * If the {@code newValue} is non-null, this method discards all other properties.
     *
     * @param  newValue  the new distance, or {@code null}.
     * @throws IllegalArgumentException if the given value is NaN, zero or negative.
     *
     * @since SIS 0.5
     */
    public void setVertical(final Length newValue) {
        if (ensurePositive(DefaultResolution.class, "vertical", true, newValue)) {
            setProperty(VERTICAL, newValue);
        }
    }

    /**
     * Returns the angular sampling measure.
     *
     * @return the angular sampling measure, or {@code null}.
     *
     * @since SIS 0.5
     */
    @UML(identifier="angularDistance", obligation=CONDITIONAL, specification=ISO_19115)
    @ValueRange(minimum=0, isMinIncluded=false)
    public Angle getAngularDistance() {
        return (property == ANGULAR) ? (Angle) value : null;
    }

    /**
     * Sets the angular sampling measure.
     * If the {@code newValue} is non-null, this method discards all other properties.
     *
     * @param  newValue  the new distance, or {@code null}.
     * @throws IllegalArgumentException if the given value is NaN, zero or negative.
     *
     * @since SIS 0.5
     */
    public void setAngularDistance(final Angle newValue) {
        if (ensurePositive(DefaultResolution.class, "angular", true, newValue)) {
            setProperty(ANGULAR, newValue);
        }
    }

    /**
     * Returns a brief textual description of the spatial resolution of the resource.
     *
     * @return textual description of the spatial resolution, or {@code null}.
     *
     * @since SIS 0.5
     */
    @XmlElement(name = "levelOfDetail")
    @XmlJavaTypeAdapter(InternationalStringAdapter.Since2014.class)
    @UML(identifier="levelOfDetail", obligation=CONDITIONAL, specification=ISO_19115)
    public InternationalString getLevelOfDetail() {
        return (property == TEXT) ? (InternationalString) value : null;
    }

    /**
     * Sets the textual description of the spatial resolution of the resource.
     * If the {@code newValue} is non-null, this method discards all other properties.
     *
     * @param  newValue  the new distance.
     *
     * @since SIS 0.5
     */
    public void setLevelOfDetail(final InternationalString newValue) {
        setProperty(TEXT, newValue);
    }




    /*
     ┏━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┓
     ┃                                                                                  ┃
     ┃                               XML support with JAXB                              ┃
     ┃                                                                                  ┃
     ┃        The following methods are invoked by JAXB using reflection (even if       ┃
     ┃        they are private) or are helpers for other methods invoked by JAXB.       ┃
     ┃        Those methods can be safely removed if Geographic Markup Language         ┃
     ┃        (GML) support is not needed.                                              ┃
     ┃                                                                                  ┃
     ┗━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━┛
     */

    /**
     * Returns the vertical sampling distance in metres.
     */
    @SuppressWarnings("unused")
    @XmlElement(name = "vertical")
    @XmlJavaTypeAdapter(GO_Real.Since2014.class)
    private Double getVerticalValue() {
        final Length m = getVertical();
        return (m == null) ? null : m.to(Units.METRE).getValue().doubleValue();
    }

    /**
     * Sets the vertical sampling distance in metres.
     */
    @SuppressWarnings("unused")
    private void setVerticalValue(final Double newValue) {
        setVertical(newValue == null ? null : Quantities.create(newValue, Units.METRE));
    }

    /**
     * Returns the angular sampling measure in degrees.
     */
    @SuppressWarnings("unused")
    @XmlElement(name = "angularDistance")
    @XmlJavaTypeAdapter(GO_Real.Since2014.class)
    private Double getAngularDistanceValue() {
        final Angle m = getAngularDistance();
        return (m == null) ? null : m.to(Units.DEGREE).getValue().doubleValue();
    }

    /**
     * Sets the angular sampling measure in degrees.
     */
    @SuppressWarnings("unused")
    private void setAngularDistanceValue(final Double newValue) {
        setAngularDistance(newValue == null ? null : Quantities.create(newValue, Units.DEGREE));
    }
}
