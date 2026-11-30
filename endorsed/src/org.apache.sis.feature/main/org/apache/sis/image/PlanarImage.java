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
package org.apache.sis.image;

import java.awt.Image;
import java.awt.Shape;
import java.awt.Rectangle;
import java.awt.image.ColorModel;
import java.awt.image.SampleModel;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.awt.image.WritableRenderedImage;
import java.awt.image.RenderedImage;
import java.awt.image.ImagingOpException;
import java.awt.image.TileObserver;
import java.util.Objects;
import java.util.Vector;
import java.util.function.DoubleUnaryOperator;
import static java.lang.Math.multiplyFull;
import org.apache.sis.util.Classes;
import org.apache.sis.util.Disposable;
import org.apache.sis.util.resources.Errors;
import org.apache.sis.coverage.SampleDimension;
import org.apache.sis.coverage.grid.GridGeometry;       // For javadoc
import org.apache.sis.image.internal.Summarizer;
import org.apache.sis.image.internal.shared.RasterFactory;
import org.apache.sis.image.internal.shared.ImageUtilities;
import org.apache.sis.image.internal.shared.TileOpExecutor;
import org.apache.sis.image.internal.shared.WritableUntiledImage;
import org.apache.sis.feature.internal.Resources;
import org.apache.sis.pending.jdk.JDK18;


/**
 * Base class of {@link RenderedImage} implementations in Apache SIS.
 * The "Planar" part in the class name emphasizes that this image is a representation
 * of two-dimensional data and should not contain an image with three-dimensional effects.
 * Planar images can be used as data storage for {@link org.apache.sis.coverage.grid.GridCoverage2D}.
 *
 * <div class="note"><b>Inspirational source:</b>
 * this class takes some inspiration from the {@code javax.media.jai.PlanarImage}
 * class defined in the <cite>Java Advanced Imaging</cite> (<abbr>JAI</abbr>) library.
 * That excellent library was 20 years in advance on thematic like defining a chain of image operations,
 * multi-threaded execution, distribution over a computer network, <i>etc.</i>
 * But unfortunately the <abbr>JAI</abbr> library does not seems to be maintained anymore.
 * We do not try to reproduce the full set of JAI functionalities here, but we progressively
 * reproduce some little bits of functionalities as they are needed by Apache SIS.</div>
 *
 * <p>The default method implementations are suitable for images with with a numbering of pixel coordinates
 * and tile indices starting at zero. Subclasses need to implement at least the following methods:</p>
 * <ul>
 *   <li>{@link #getWidth()}       — the image width in pixels.</li>
 *   <li>{@link #getHeight()}      — the image height in pixels.</li>
 *   <li>{@link #getTileWidth()}   — the tile width in pixels.</li>
 *   <li>{@link #getTileHeight()}  — the tile height in pixels.</li>
 *   <li>{@link #getTile(int,int)} — the tile at given tile indices.</li>
 * </ul>
 *
 * <p>If pixel coordinates or tile indices do not start at zero,
 * then subclasses shall also override the following methods:</p>
 * <ul>
 *   <li>{@link #getMinX()}        — the minimum <var>x</var> coordinate (inclusive) of the image.</li>
 *   <li>{@link #getMinY()}        — the minimum <var>y</var> coordinate (inclusive) of the image.</li>
 *   <li>{@link #getMinTileX()}    — the minimum tile index in the <var>x</var> direction.</li>
 *   <li>{@link #getMinTileY()}    — the minimum tile index in the <var>y</var> direction.</li>
 * </ul>
 *
 * Default implementations are provided for {@link #getNumXTiles()}, {@link #getNumYTiles()},
 * {@link #getTileGridXOffset()}, {@link #getTileGridYOffset()}, {@link #getData()},
 * {@link #getData(Rectangle)} and {@link #copyData(WritableRaster)}
 * in terms of above methods.
 *
 * <h2>Writing in a planar image</h2>
 * Some subclasses may implement the {@link WritableRenderedImage} interface. If this image is writable,
 * then the {@link WritableRenderedImage#getWritableTile WritableRenderedImage.getWritableTile(…)} and
 * {@link WritableRenderedImage#releaseWritableTile releaseWritableTile(…)} methods should be invoked in
 * {@code try ... finally} blocks like below:
 *
 * {@snippet lang="java" :
 *     WritableRenderedImage image = ...;
 *     WritableRaster tile = image.getWritableTile(tileX, tileY);
 *     try {
 *         // Do some process on the tile.
 *     } finally {
 *         image.releaseWritableTile(tileX, tileY);
 *     }
 *     }
 *
 * This is recommended because implementations may count the number of acquisitions and releases for deciding
 * when to notify the {@linkplain TileObserver tile observers}. Some implementations may also acquire and release
 * synchronization locks in the {@code getWritableTile(…)} and {@code releaseWritableTile(…)} methods.
 * Apache SIS <a href="https://issues.apache.org/jira/browse/SIS-487">does not yet define a synchronization policy</a>
 * for {@link WritableRenderedImage}, but such policy may be defined in a future version.
 *
 * @author  Johann Sorel (Geomatys)
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 *
 * @since SIS 1.1
 */
public abstract class PlanarImage implements RenderedImage {
    /**
     * The {@value} value for identifying code expecting exactly 2 dimensions.
     */
    static final int BIDIMENSIONAL = 2;

    /**
     * Key for a property storing the name of the source of the data rendered by this image.
     * The name can be used as a label in a graphical user interface or for debugging purposes,
     * but should not be used as identifier since the name is not guaranteed to be unique.
     * For example, if the image is a subset of a large source, many subsets may exist with the same source name.
     *
     * <p>The property value can be any object for which the {@link Object#toString()} method returns the name.</p>
     *
     * @see org.apache.sis.storage.DataStore#getDisplayName()
     * @see org.apache.sis.storage.Resource#getIdentifier()
     *
     * @since SIS 1.7
     */
    public static final String SOURCE_NAME_KEY = "org.apache.sis.SourceName";

    /**
     * Key for a property identifying the grid dimensions that are represented as a two-dimensional image.
     * For an image which is the result of {@linkplain org.apache.sis.coverage.grid.GridCoverage#render
     * rendering a two-dimensional slice} of a multi-dimensional grid coverage, this property maps the
     * <var>x</var> and <var>y</var> axes of this image to the dimensions of the grid of the source coverage.
     *
     * <p>The property value is an {@code int[]} array of length 2.
     * The value at array index 0 identifies the source grid dimension of the <var>x</var> image axis, which is usually 0.
     * The value at array index 1 identifies the source grid dimension of the <var>y</var> image axis, which is usually 1.</p>
     *
     * @see org.apache.sis.coverage.grid.ImageRenderer#getXYDimensions()
     * @see org.apache.sis.coverage.grid.GridExtent#getSubspaceDimensions(int)
     *
     * @since SIS 1.5
     */
    public static final String XY_DIMENSIONS_KEY = "org.apache.sis.XYDimensions";

    /**
     * Key for a property defining a conversion from pixel coordinates to "real world" coordinates.
     * Other information include an envelope in "real world" coordinates and an estimation of pixel resolution.
     * The value is a {@link GridGeometry} instance with following properties:
     *
     * <ul>
     *   <li>The {@linkplain GridGeometry#getDimension() number of grid dimensions} is always 2.</li>
     *   <li>The number of {@linkplain GridGeometry#getReferenceSystem() <abbr>CRS</abbr>} dimensions is always 2.</li>
     *   <li>The {@linkplain GridGeometry#getExtent() grid extent} is the {@linkplain #getBounds() image bounds}.</li>
     *   <li>The {@linkplain GridGeometry#getGridToCRS grid to CRS} map pixel coordinates to "real world" coordinates
     *       (always two-dimensional).</li>
     * </ul>
     *
     * @see org.apache.sis.coverage.grid.ImageRenderer#getImageGeometry(int)
     */
    public static final String GRID_GEOMETRY_KEY = "org.apache.sis.GridGeometry";

    /**
     * Key for a property giving an estimation of positional accuracy, typically in metres or pixel units.
     * Pixel positions may have limited accuracy when they are computed by
     * {@linkplain org.opengis.referencing.operation.Transformation coordinate transformations}.
     * The position may also be inaccurate because of approximation applied for faster rendering.
     *
     * <p>Values should be instances of <code>{@link javax.measure.Quantity[]}</code>. The array length
     * is typically 1 or 2. If accuracy is limited by a coordinate transformation, then the array should contain an
     * {@linkplain org.apache.sis.referencing.CRS#getLinearAccuracy accuracy expressed in a linear unit} such as meter.
     * If accuracy is limited by an {@linkplain ImageProcessor#setPositionalAccuracyHints approximation applied during
     * resampling operation}, then the array should contain an accuracy expressed in
     * {@linkplain org.apache.sis.measure.Units#PIXEL pixel units}.</p>
     *
     * @see ResampledImage#POSITIONAL_CONSISTENCY_KEY
     * @see org.opengis.referencing.operation.Transformation#getCoordinateOperationAccuracy()
     */
    public static final String POSITIONAL_ACCURACY_KEY = "org.apache.sis.PositionalAccuracy";

    /**
     * Key for a property defining a conversion from pixel values to the units of measurement.
     * The value should be an array of {@link SampleDimension} instances.
     * The array length should be the number of bands.
     * The array may contain null elements if this information is missing in some bands.
     *
     * <div class="note"><b>Example:</b> null elements may happen if this image is an
     * {@linkplain ImageProcessor#aggregateBands(RenderedImage...) aggregation of bands}
     * of two or more images, and some but not all images define this property.</div>
     *
     * @see org.apache.sis.coverage.grid.GridCoverage#getSampleDimensions()
     *
     * @since SIS 1.4
     */
    public static final String SAMPLE_DIMENSIONS_KEY = "org.apache.sis.SampleDimensions";

    /**
     * Key of a property defining the resolutions of sample values in each band. This property is recommended
     * for images having sample values as floating point numbers. For example if sample values were computed by
     * <var>value</var> = <var>integer</var> × <var>scale factor</var>, then the resolution is the scale factor.
     * This information can be used for choosing the number of fraction digits to show when writing sample values
     * in text format.
     *
     * <p><em>Resolution is not accuracy.</em>
     * There is no guarantee that the data accuracy is as good as the resolution given by this property.</p>
     *
     * <p>Values should be instances of {@code double[]}.
     * The array length should be the number of bands. This property may be computed automatically during
     * {@linkplain org.apache.sis.coverage.grid.GridCoverage#forConvertedValues(boolean) conversions from
     * integer values to floating point values}. Values should be strictly positive and finite but may be
     * {@link Double#NaN} if this information is unknown for a band.</p>
     */
    public static final String SAMPLE_RESOLUTIONS_KEY = "org.apache.sis.SampleResolutions";

    /**
     * Key of property providing statistics on sample values in each band. Providing a value for this key
     * is recommended when those statistics are known in advance (for example if they are provided in some
     * metadata of a raster format). Statistics are useful for stretching a color palette over the values
     * actually used in an image.
     *
     * <p>Values should be instances of <code>{@linkplain org.apache.sis.math.Statistics}[]</code>.
     * The array length should be the number of bands. Some array elements may be {@code null}
     * if the statistics are not available for all bands.</p>
     *
     * <p>Statistics are only indicative. They may be computed on a subset of the sample values.
     * If this property is not provided, some image rendering or exportation processes may have
     * to {@linkplain ImageProcessor#statistics compute statistics themselves} by iterating over
     * pixel values, which can be costly.</p>
     *
     * @see ImageProcessor#statistics(RenderedImage, Shape, DoubleUnaryOperator...)
     */
    public static final String STATISTICS_KEY = "org.apache.sis.Statistics";

    /**
     * Key of property providing a mask for missing values. Values should be instances of {@link RenderedImage}
     * with a single band, binary sample values and a color model of {@link java.awt.Transparency#BITMASK} type.
     * The binary values 0 and 1 are alpha values: 0 for fully transparent pixels and 1 for fully opaque pixels.
     * For every pixel (<var>x</var>,<var>y</var>) in this image, the pixel at the same coordinates in the mask
     * is either fully transparent (sample value 0) if the sample value in this image is valid, or fully opaque
     * (sample value 1) if the sample value in this image is invalid ({@link Float#NaN}).
     *
     * <p>If this {@code PlanarImage} has more than one band, then the value for this property is the overlay of
     * masks of each band: pixels are 0 when sample values are valid in all bands, and 1 when sample value is
     * invalid in at least one band.</p>
     *
     * <p>Note that it is usually not necessary to use masks explicitly in Apache SIS because missing values
     * are represented by {@link Float#NaN}. This property is provided for algorithms that cannot work with
     * NaN values.</p>
     */
    public static final String MASK_KEY = "org.apache.sis.Mask";

    /**
     * The observers, or {@code null} if none. This is a copy-on-write array:
     * values are never modified after construction (new arrays are created).
     *
     * This field is declared volatile because it is read without synchronization by
     * {@link #markTileWritable(int, int, boolean)}. Since this is a copy-on-write array,
     * it is okay to omit synchronization for that method but we still need the memory effect.
     *
     * @see #addTileObserver(TileObserver)
     * @see #removeTileObserver(TileObserver)
     */
    @SuppressWarnings("VolatileArrayField")
    private volatile TileObserver[] observers;

    /**
     * Creates a new rendered image.
     */
    protected PlanarImage() {
    }

    /**
     * Returns the immediate sources of image data for this image.
     * This method returns {@code null} if the image has no information about its immediate sources.
     * It returns an empty vector if the image object has no immediate sources.
     *
     * <p>The default implementation returns {@code null}.
     * Note that this is not equivalent to an empty vector.</p>
     *
     * @return the immediate sources, or {@code null} if unknown.
     */
    @Override
    @SuppressWarnings("UseOfObsoleteCollectionType")
    public Vector<RenderedImage> getSources() {
        return null;
    }

    /**
     * Gets a property from this image. The property to get is identified by the specified key.
     * The set of available keys is given by {@link #getPropertyNames()} and depends on the image instance.
     * The following table gives examples of keys recognized by some Apache SIS {@link RenderedImage} instances:
     *
     * <table class="sis">
     *   <caption>Examples of property keys</caption>
     *   <tr>
     *     <th>Keys</th>
     *     <th>Values</th>
     *   </tr><tr>
     *     <td>{@value #XY_DIMENSIONS_KEY}</td>
     *     <td>Indexes of the dimensions of the source grid which are represented as a rendered image.</td>
     *   </tr><tr>
     *     <td>{@value #GRID_GEOMETRY_KEY}</td>
     *     <td>Conversion from pixel coordinates to "real world" coordinates.</td>
     *   </tr><tr>
     *     <td>{@value #POSITIONAL_ACCURACY_KEY}</td>
     *     <td>Estimation of positional accuracy, typically in metres or pixel units.</td>
     *   </tr><tr>
     *     <td>{@value #SAMPLE_DIMENSIONS_KEY}</td>
     *     <td>Conversions from pixel values to the units of measurement for each band.</td>
     *   </tr><tr>
     *     <td>{@value #SAMPLE_RESOLUTIONS_KEY}</td>
     *     <td>Resolutions of sample values in each band.</td>
     *   </tr><tr>
     *     <td>{@value #STATISTICS_KEY}</td>
     *     <td>Minimum, maximum and mean values for each band.</td>
     *   </tr><tr>
     *     <td>{@value #MASK_KEY}</td>
     *     <td>Image with transparent pixels at locations of valid values and opaque pixels elsewhere.</td>
     *   </tr><tr>
     *     <td>{@value ResampledImage#POSITIONAL_CONSISTENCY_KEY}</td>
     *     <td>Estimation of positional error for each pixel as a consistency check.</td>
     *   </tr><tr>
     *     <td>{@value ComputedImage#SOURCE_PADDING_KEY}</td>
     *     <td>Amount of additional source pixels needed on each side of a destination pixel for computing its value.</td>
     *   </tr>
     * </table>
     *
     * This method shall return {@link Image#UndefinedProperty} if the specified property is not defined.
     * The default implementation returns {@link Image#UndefinedProperty} in all cases.
     *
     * @param  key  the name of the property to get.
     * @return the property value, or {@link Image#UndefinedProperty} if none.
     */
    @Override
    public Object getProperty(String key) {
        Objects.requireNonNull(key);
        return Image.UndefinedProperty;
    }

    /**
     * Returns the names of all recognized properties,
     * or {@code null} if this image has no properties.
     * This method may conservatively return the names of properties that <em>may</em> exist,
     * when checking if they actually exist would cause a potentially costly computation.
     *
     * <p>The default implementation returns {@code null}.</p>
     *
     * @return names of all recognized properties, or {@code null} if none.
     */
    @Override
    public String[] getPropertyNames() {
        return null;
    }

    /**
     * Returns a shape containing all pixels that are valid in this image.
     * The returned shape may conservatively contain more than the minimal set of valid pixels.
     * It should be relatively quick to compute. In particular, invoking this method should not
     * cause the calculation of tiles (e.g. for searching NaN sample values).
     * The shape should be fully contained inside the image {@linkplain #getBounds() bounds}.
     *
     * <h4>Default implementation</h4>
     * The default implementation returns {@link #getBounds()}.
     *
     * @return a shape containing all pixels that are valid. Not necessarily the smallest shape
     *         containing those pixels, but shall be fully contained inside the image bounds.
     *
     * @since SIS 1.5
     */
    public Shape getValidArea() {
        return getBounds();
    }

    /**
     * Returns the image location (<var>x</var>, <var>y</var>) and image size (<var>width</var>, <var>height</var>).
     * This is a convenience method encapsulating the results of 4 method calls in a single object.
     *
     * @return the image location and image size as a new rectangle.
     *
     * @see #getMinX()
     * @see #getMinY()
     * @see #getWidth()
     * @see #getHeight()
     */
    public Rectangle getBounds() {
        return ImageUtilities.getBounds(this);
    }

    /**
     * Returns the minimum <var>x</var> coordinate (inclusive) of this image.
     *
     * <p>Default implementation returns zero.
     * Subclasses shall override this method if the image starts at another coordinate.</p>
     *
     * @return the minimum <var>x</var> coordinate (column) of this image.
     */
    @Override
    public int getMinX() {
        return 0;
    }

    /**
     * Returns the minimum <var>y</var> coordinate (inclusive) of this image.
     *
     * <p>The default implementation returns zero.
     * Subclasses shall override this method if the image starts at another coordinate.</p>
     *
     * @return the minimum <var>y</var> coordinate (row) of this image.
     */
    @Override
    public int getMinY() {
        return 0;
    }

    /**
     * Returns the minimum tile index in the <var>x</var> direction.
     *
     * <p>The default implementation returns zero.
     * Subclasses shall override this method if the tile grid starts at another index.</p>
     *
     * @return the minimum tile index in the <var>x</var> direction.
     */
    @Override
    public int getMinTileX() {
        return 0;
    }

    /**
     * Returns the minimum tile index in the <var>y</var> direction.
     *
     * <p>The default implementation returns zero.
     * Subclasses shall override this method if the tile grid starts at another index.</p>
     *
     * @return the minimum tile index in the <var>y</var> direction.
     */
    @Override
    public int getMinTileY() {
        return 0;
    }

    /**
     * Returns the width of tiles in this image. All tiles must have the same width.
     * The default implementation returns {@link SampleModel#getWidth()}.
     *
     * @return the width (in pixels) of all tiles in this image.
     *
     * @see #getSampleModel()
     * @since SIS 1.8
     */
    @Override
    public int getTileWidth() {
        return getSampleModel().getWidth();
    }

    /**
     * Returns the height of tiles in this image. All tiles must have the same height.
     * The default implementation returns {@link SampleModel#getHeight()}.
     *
     * @return the height (in pixels) of all tiles in this image.
     *
     * @see #getSampleModel()
     * @since SIS 1.8
     */
    @Override
    public int getTileHeight() {
        return getSampleModel().getHeight();
    }

    /**
     * Returns the number of tiles in the <var>x</var> direction.
     *
     * <p>The default implementation computes this value from {@link #getWidth()} and {@link #getTileWidth()}
     * on the assumption that {@link #getMinX()} is the coordinate of the leftmost pixels of tiles located at
     * {@link #getMinTileX()} index. This assumption can be verified by {@link #verify()}.</p>
     *
     * @return returns the number of tiles in the <var>x</var> direction.
     */
    @Override
    public int getNumXTiles() {
        /*
         * If assumption documented in javadoc does not hold, the calculation performed here would need to be
         * more complicated: compute tile index of minX, compute tile index of maxX, return difference plus 1.
         */
        return JDK18.ceilDiv(getWidth(), getTileWidth());
    }

    /**
     * Returns the number of tiles in the <var>y</var> direction.
     *
     * <p>The default implementation computes this value from {@link #getHeight()} and {@link #getTileHeight()}
     * on the assumption that {@link #getMinY()} is the coordinate of the uppermost pixels of tiles located at
     * {@link #getMinTileY()} index. This assumption can be verified by {@link #verify()}.</p>
     *
     * @return returns the number of tiles in the <var>y</var> direction.
     */
    @Override
    public int getNumYTiles() {
        return JDK18.ceilDiv(getHeight(), getTileHeight());
    }

    /**
     * Returns the <var>x</var> coordinate of the upper-left pixel of tile (0, 0).
     * That tile (0, 0) may not actually exist.
     *
     * <p>The default implementation computes this value from {@link #getMinX()},
     * {@link #getMinTileX()} and {@link #getTileWidth()}.</p>
     *
     * @return the <var>x</var> offset of the tile grid relative to the origin.
     */
    @Override
    public int getTileGridXOffset() {
        // We may have temporary `int` overflow after multiplication but exact result after addition.
        return Math.toIntExact(getMinX() - multiplyFull(getMinTileX(), getTileWidth()));
    }

    /**
     * Returns the <var>y</var> coordinate of the upper-left pixel of tile (0, 0).
     * That tile (0, 0) may not actually exist.
     *
     * <p>The default implementation computes this value from {@link #getMinY()},
     * {@link #getMinTileY()} and {@link #getTileHeight()}.</p>
     *
     * @return the <var>y</var> offset of the tile grid relative to the origin.
     */
    @Override
    public int getTileGridYOffset() {
        return Math.toIntExact(getMinY() - multiplyFull(getMinTileY(), getTileHeight()));
    }

    /**
     * Verifies that an index is inside the expected range of tile indices.
     * If the index is out of bounds, then this method throws an {@code IndexOutOfBoundsException}
     * for consistency with {@link java.awt.image.BufferedImage#getTile(int, int)} public contract.
     *
     * @param  name   name of the argument to validate (usually {@code "tileX"} or {@code "tileY"}).
     * @param  min    the minimum valid tile index (usually {@link #getMinTileX()} or {@link #getMinTileY()}).
     * @param  count  the number of tiles (usually {@link #getNumXTiles()} or {@link #getNumYTiles()}).
     * @param  index  the tile index to validate.
     * @throws IndexOutOfBoundsException if the given tile index is out of bounds.
     *
     * @since SIS 1.7
     */
    protected static void checkTileIndex(final String name, final int min, final int count, final int index) {
        final int max = min + (count - 1);
        if (index < min || index > max) {
            throw new IndexOutOfBoundsException(Errors.format(
                    Errors.Keys.ValueOutOfRange_4, name, min, max, index));
        }
    }

    /**
     * Creates a raster with the same sample model as this image and with the given size and location.
     * This method does not verify argument validity.
     */
    private WritableRaster createWritableRaster(final Rectangle aoi) {
        return RasterFactory.createWritableRaster(getSampleModel(), aoi);
    }

    /**
     * Returns a copy of this image as one large tile.
     * The returned raster will not be updated if this image is changed.
     * Invoking this method is equivalent to invoking {@code copyData(null)}.
     *
     * <h4>Warning about memory usage</h4>
     * Invoking this method may cause an {@link OutOfMemoryError}.
     * A {@code PlanarImage} may represent an image theoretically larger than the memory capacity,
     * but in which data loading or calculation are deferred until first needed on a tile-by-tile basis.
     * Invoking this method causes the immediate calculation of all tiles, which may exceed memory capacity.
     * This method should be invoked only when the caller has verified that the image is reasonably small.
     *
     * @return a copy of this image as one large tile.
     *
     * @see #copyData(WritableRaster)
     */
    @Override
    public Raster getData() {
        return copyData(null);
    }

    /**
     * Returns a copy of an arbitrary region of this image.
     * The given Area Of Interest (<abbr>AOI</abbr>) shall be contained inside the image bounds,
     * The returned raster will not be updated if this image is changed.
     *
     * @param  aoi  the region of this image to copy.
     * @return a copy of this image in the given area of interest.
     * @throws IllegalArgumentException if the given rectangle is empty or is not contained inside this image bounds.
     */
    @Override
    public Raster getData(Rectangle aoi) {
        aoi = new Rectangle(aoi);
        if (aoi.isEmpty()) {
            throw new IllegalArgumentException(Errors.format(Errors.Keys.EmptyArgument_1, "aoi"));
        }
        if (!getBounds().contains(aoi)) {
            throw new IllegalArgumentException(Errors.format(Errors.Keys.OutsideDomainOfValidity));
        }
        final WritableRaster target = createWritableRaster(aoi);
        copyData(aoi, this, target);
        return target;
    }

    /**
     * Copies an arbitrary rectangular region of this image to the supplied writable raster.
     * The region to be copied is determined from the bounds of the supplied target raster.
     * The supplied raster must have a {@link SampleModel} that is compatible with this image.
     * If the given raster is {@code null}, a new raster is created by this method.
     *
     * <h4>Handling of regions outside the image bounds</h4>
     * The bounds of the {@code target} raster should intersect the bounds of this image,
     * but this method nevertheless accepts target raster located anywhere.
     * Only the pixels inside the intersection are copied and the other pixels are unchanged.
     * This tolerance is useful when using tile sizes that are not divisor of the image size.
     * Note that different {@link RenderedImage} implementations may have different policies.
     *
     * <h4>Warning about memory usage</h4>
     * Invoking this method with a {@code null} argument may cause an {@link OutOfMemoryError}.
     * A {@code PlanarImage} may represent an image theoretically larger than the memory capacity,
     * but in which data loading or calculation are deferred until first needed on a tile-by-tile basis.
     * A null argument causes the immediate calculation of all tiles, which may exceed memory capacity.
     *
     * @param  target  the raster to hold a copy of this image, or {@code null}.
     * @return the given raster if it was not null, or a new raster otherwise.
     */
    @Override
    public WritableRaster copyData(WritableRaster target) {
        final Rectangle aoi;
        if (target != null) {
            aoi = target.getBounds();
            ImageUtilities.clipBounds(this, aoi);
        } else {
            aoi = getBounds();
            target = createWritableRaster(aoi);
        }
        if (!aoi.isEmpty()) {
            copyData(aoi, this, target);
        }
        return target;
    }

    /**
     * Implementation of {@link #getData()}, {@link #getData(Rectangle)} and {@link #copyData(WritableRaster)}.
     * It is caller responsibility to ensure that all arguments are non-null and that the rectangle is contained
     * inside both this image and the given raster.
     *
     * @param  aoi     the region of the {@code source} image to copy.
     * @param  source  the source of pixel data.
     * @param  target  the raster to hold a copy of the source image.
     */
    static void copyData(final Rectangle aoi, final RenderedImage source, final WritableRaster target) {
        /*
         * Iterate over all tiles that interesect the specified area of interest (AOI).
         * For each tile, delegate to `WritableRaster.setRect(…)` because that method is
         * overridden with optimized implementations in various Sun's raster subclasses.
         * Note that `t` rectangle should never be empty because we restrict iteration
         * to the tiles that intersect the given area of interest.
         */
        final TileOpExecutor executor = new TileOpExecutor(source, aoi) {
            /** Invoked for each tile to copy to target raster. */
            @Override protected void readFrom(Raster tile) {
                final Rectangle bounds = tile.getBounds();
                final Rectangle t = aoi.intersection(bounds);
                if (!t.equals(bounds)) {
                    tile = tile.createChild(t.x, t.y, t.width, t.height, t.x, t.y, null);
                }
                target.setRect(tile);
            }
        };
        executor.readFrom(source);
    }

    /**
     * Notifies this image that tiles will be computed soon in the given region.
     * The method contract is given by {@link ComputedImage#prefetch(Rectangle)}.
     *
     * @param  tiles  indices of the tiles which will be prefetched.
     * @return handler on which to invoke {@code dispose()} after the prefetch operation
     *         completed (successfully or not), or {@code null} if none.
     * @throws ImagingOpException if an error occurred while preparing tile computation.
     */
    Disposable prefetch(Rectangle tiles) {
        return null;
    }

    /**
     * Adds an observer to be notified when a tile is about to be modified.
     * A tile can be modified directly if this image implements the {@link WritableRenderedImage} interface
     * and a tile has been acquired for writing, or indirectly if this image is computed from other sources
     * and one of the source images changed. In the latter case, the given listener should be an instance of
     * {@link Observer} in order to be notified even if this image is not a {@link WritableRenderedImage}.
     *
     * <p>This method can ignore the given observer if it will never be notified about any update event.
     * For example, if this image never emit update events, or if this image is a read-only view but the
     * given observer does not implement the {@link Observer} interface, then the observer is ignored.
     * The intent is to avoid unnecessary strong references for reducing the risk of memory leaks.</p>
     *
     * @param  observer  the observer to notify, ignored if {@code null}.
     *         If already present, it will receive multiple notifications.
     *
     * @see WritableRenderedImage#addTileObserver(TileObserver)
     * @see Observer
     *
     * @since SIS 1.8
     */
    public synchronized void addTileObserver(final TileObserver observer) {
        if (observer instanceof Observer || this instanceof WritableRenderedImage) {
            // Following can trig the registration of listeners on source images.
            if (mayFireTileUpdates()) {
                observers = WritableUntiledImage.addTileObserver(observers, observer);
            }
        }
    }

    /**
     * Removes an observer from the list of observers notified when a tile is modified.
     * If the observer was not registered, nothing happens.
     * If the observer was registered for multiple notifications, it will now be registered for one fewer.
     *
     * @param  observer  the observer to stop notifying. Ignored if {@code null} or absent.
     *
     * @see WritableRenderedImage#removeTileObserver(TileObserver)
     *
     * @since SIS 1.8
     */
    public synchronized void removeTileObserver(final TileObserver observer) {
        observers = WritableUntiledImage.removeTileObserver(observers, observer);
    }

    /**
     * Notifies all listeners that a tile is about to be modified or has been modified.
     * For each observer, one of the following methods is invoked, in preference order:
     *
     * <ul>
     *   <li>{@link TileObserver#tileUpdate(WritableRenderedImage, int, int, boolean)
     *       TileObserver.tileUpdate(WritableRenderedImage, …)} if this image is writable.</li>
     *   <li>{@link Observer#tileUpdate(RenderedImage, int, int, boolean)
     *       PlanarImage.Observer.tileUpdate(RenderedImage, …)} if the observer implements {@code Observer}.</li>
     *   <li>Otherwise, no method is invoked.</li>
     * </ul>
     *
     * @param  tileX    the <var>x</var> index of the modified tile.
     * @param  tileY    the <var>y</var> index of the modified tile.
     * @param  writing  {@code true} if the tile will be modified, or {@code false} if the modification is done.
     *
     * @since SIS 1.8
     */
    protected void fireTileUpdate(final int tileX, final int tileY, final boolean writing) {
        @SuppressWarnings("LocalVariableHidesMemberVariable")
        final TileObserver[] observers = this.observers;
        if (observers != null) {
            if (this instanceof WritableRenderedImage) {
                final var writable = (WritableRenderedImage) this;
                for (final TileObserver observer : observers) {
                    observer.tileUpdate(writable, tileX, tileY, writing);
                }
            } else {
                for (final TileObserver observer : observers) {
                    if (observer instanceof Observer) {
                        ((Observer) observer).tileUpdate(this, tileX, tileY, writing);
                    }
                }
            }
        }
    }

    /**
     * Returns whether this image may notify its observers about tile updates.
     * In case of doubt (implementations that we do not control), conservatively returns {@code true}.
     * A value of {@code false} does not necessarily means that the image content will never change,
     * but it means that this image will never be notified about such changes and therefore it is not
     * worth to keep references to observers.
     *
     * <p>This method is ignored if this image implements the {@link WritableRenderedImage} interface.
     * In such case, this method may return {@code false} even if tile update events are expected.</p>
     *
     * @return whether tile update events may occur.
     */
    boolean mayFireTileUpdates() {
        return true;
    }

    /**
     * Adds an observer to the given image if possible.
     * Returns {@code false} if the listener has been ignored.
     * The return value can be used for avoiding to keep unnecessary references to source images,
     * for reducing the risk of memory leak (images may potentially hold large amount of memory).
     *
     * @param  image     the image on which to add an observer.
     * @param  observer  the observer to add.
     * @return whether a listener has been added.
     */
    static boolean addTileObserver(final RenderedImage image, final TileObserver observer) {
        if (image instanceof PlanarImage) {
            final var t = (PlanarImage) image;
            synchronized (t) {
                final TileObserver[] observers = t.observers;
                t.addTileObserver(observer);
                return t.observers != observers;
            }
        } else if (image instanceof WritableRenderedImage) {
            ((WritableRenderedImage) image).addTileObserver(observer);
            return true;
        }
        return false;
    }

    /**
     * Removes an observer from the given image if present.
     *
     * @param  image     the image from which to remove an observer.
     * @param  observer  the observer to remove.
     */
    static void removeTileObserver(final RenderedImage image, final TileObserver observer) {
        if (image instanceof PlanarImage) {
            ((PlanarImage) image).removeTileObserver(observer);
        } else if (image instanceof WritableRenderedImage) {
            ((WritableRenderedImage) image).removeTileObserver(observer);
        }
    }

    /**
     * An interface for objects that wish to be informed when an image is about to change or has changed.
     * This is an extension of {@link TileObserver} where the modified image is not necessarily writable.
     * The image can also be a {@linkplain ComputedImage computed image} when one of its sources changed.
     *
     * <p>When a change occurs, only one of the following methods will be invoked:</p>
     * <ul>
     *   <li>{@link #tileUpdate(WritableRenderedImage, int, int, boolean) tileUpdate(WritableRenderedImage, …)}
     *       if the image that owns the modified tile is writable.</li>
     *   <li>{@link #tileUpdate(RenderedImage, int, int, boolean) tileUpdate(RenderedImage, …)} otherwise.</li>
     * </ul>
     *
     * Because the default implementation of the former delegates to the latter,
     * it is okay to implement only the latter.
     *
     * @author  Martin Desruisseaux (Geomatys)
     * @version 1.8
     *
     * @since SIS 1.8
     */
    public interface Observer extends TileObserver {
        /**
         * Invoked when a tile has been checked out for writing or has been released.
         * The default implementation delegates to
         * {@link #tileUpdate(RenderedImage, int, int, boolean) tileUpdate(RenderedImage, …)}.
         *
         * @param image  the writable image that owns the modified tile.
         * @param tileX  the <var>x</var> index of the tile to acquire or release.
         * @param tileY  the <var>y</var> index of the tile to acquire or release.
         * @param willBeWritable {@code true} if the tile will be grabbed for writing,
         *        or {@code false} if the tile is being released.
         */
        @Override
        default void tileUpdate(WritableRenderedImage image, int tileX, int tileY, boolean willBeWritable) {
            tileUpdate((RenderedImage) image, tileX, tileY, willBeWritable);
        }

        /**
         * Invoked when a tile is about to be updated, and after the update is done.
         *
         * @param image    the image that owns the modified tile.
         * @param tileX    the <var>x</var> index of the modified tile.
         * @param tileY    the <var>y</var> index of the modified tile.
         * @param writing  {@code true} if the tile will be modified, or {@code false} if the modification is done.
         */
        void tileUpdate(RenderedImage image, int tileX, int tileY, boolean writing);
    }

    /**
     * Ensures that a user supplied color model is compatible with the sample model.
     * This is a helper method for argument validation in sub-classes constructors.
     *
     * @param  sampleModel the sample model of this image.
     * @param  colors  the color model to validate. Can be {@code null}.
     * @throws IllegalArgumentException if the color model is incompatible.
     */
    static void ensureCompatible(final SampleModel sampleModel, final ColorModel colors) {
        final String erroneous = verifyCompatibility(sampleModel, colors);
        if (erroneous != null) {
            String message = Resources.format(Resources.Keys.IncompatibleColorModel);
            if (!erroneous.isEmpty()) {
                String complement = Classes.getShortClassName(colors);
                complement = Errors.format(Errors.Keys.IllegalPropertyValue_2, complement, erroneous);
                message = Resources.concatenate(message, complement);
            }
            throw new IllegalArgumentException(message);
        }
    }

    /**
     * Verifies if the color model is compatible with the sample model.
     * If the color model is incompatible, then this method returns the name of the mismatched property.
     * If the returned property is an empty string, then the mismatched property is unidentified.
     *
     * @param  sm  the sample model. Shall not be null.
     * @param  cm  the color model, or {@code null} if unspecified.
     * @return name of mismatched property (an empty string if unidentified),
     *         or {@code null} if the color model is null or is compatible.
     */
    private static String verifyCompatibility(final SampleModel sm, final ColorModel cm) {
        if (cm == null || cm.isCompatibleSampleModel(sm))  return null;
        if (cm.getTransferType()  != sm.getTransferType()) return "transferType";
        if (cm.getNumComponents() != sm.getNumBands())     return "numComponents";
        return "";
    }

    /**
     * Verifies whether image layout information are consistent. This method verifies that the coordinates
     * of image upper-left corner are equal to the coordinates of the upper-left corner of the tile in the
     * upper-left corner, and that image size is equal to the sum of the sizes of all tiles. Compatibility
     * of sample model and color model is also verified.
     *
     * <p>The default implementation may return the following identifiers, in that order
     * (i.e. this method returns the identifier of the first test that fail):</p>
     *
     * <table class="sis">
     *   <caption>Identifiers of inconsistent values</caption>
     *   <tr><th>Identifier</th>            <th>Meaning</th></tr>
     *   <tr><td>{@code "colorModel"}</td>  <td>Color model is incompatible with sample model.</td></tr>
     *   <tr><td>{@code "tileWidth"}</td>   <td>Tile width is greater than sample model width.</td></tr>
     *   <tr><td>{@code "tileHeight"}</td>  <td>Tile height is greater than sample model height.</td></tr>
     *   <tr><td>{@code "numXTiles"}</td>   <td>Number of tiles on the X axis is inconsistent with image width.</td></tr>
     *   <tr><td>{@code "numYTiles"}</td>   <td>Number of tiles on the Y axis is inconsistent with image height.</td></tr>
     *   <tr><td>{@code "tileX"}</td>       <td>{@code minTileX} and/or {@code tileGridXOffset} is inconsistent.</td></tr>
     *   <tr><td>{@code "tileY"}</td>       <td>{@code minTileY} and/or {@code tileGridYOffset} is inconsistent.</td></tr>
     *   <tr><td>{@code "width"}</td>       <td>image width is not an integer multiple of tile width.</td></tr>
     *   <tr><td>{@code "height"}</td>      <td>Image height is not an integer multiple of tile height.</td></tr>
     * </table>
     *
     * Subclasses may perform additional checks. For example, some subclasses have specialized checks
     * for {@code "minX"}, {@code "minY"}, {@code "tileGridXOffset"} and {@code "tileGridYOffset"}
     * values before to fallback on the more generic {@code "tileX"} and {@code "tileY"} above checks.
     * The returned identifiers may also have subcategories. For example {@code "colorModel"} may be
     * subdivided with {@code "colorModel.numBands"} and {@code "colorModel.transferType"}.
     *
     * <h4>Ignorable inconsistency in image properties</h4>
     * Inconsistency in {@code "width"} and {@code "height"} values may be acceptable
     * if all other verifications pass (in particular the {@code "numXTiles"} and {@code "numYTiles"} checks).
     * It happens when tiles in the last row or last column have some unused space compared to the image size.
     * This is legal in TIFF format for example. For this reason, the {@code "width"} and {@code "height"}
     * values should be checked last, after all other values have been verified consistent.
     *
     * @return {@code null} if image layout information are consistent,
     *         or the name of inconsistent attribute if a problem is found.
     */
    public String verify() {
        final int tileWidth  = getTileWidth();
        final int tileHeight = getTileHeight();
        final SampleModel sm = getSampleModel();
        if (sm != null) {
            final String cm = verifyCompatibility(sm, getColorModel());
            if (cm != null) {
                String p = "colorModel";
                if (!cm.isEmpty()) p = p + '.' + cm;
                return p;
            }
            /*
             * The SampleModel size represents the physical layout of pixels in the data buffer,
             * while the Raster may be a virtual view over a sub-region of a parent raster.
             */
            if (sm.getWidth()  < tileWidth)  return "tileWidth";
            if (sm.getHeight() < tileHeight) return "tileHeight";
        }
        long remainder = multiplyFull(getNumXTiles(), tileWidth) - getWidth();
        if (remainder != 0) {
            return (remainder >= 0 && remainder < tileWidth) ? "width" : "numXTiles";
        }
        remainder = multiplyFull(getNumYTiles(), tileHeight) - getHeight();
        if (remainder != 0) {
            return (remainder >= 0 && remainder < tileHeight) ? "height" : "numYTiles";
        }
        if (multiplyFull(getMinTileX(), tileWidth)  + getTileGridXOffset() != getMinX()) return "tileX";
        if (multiplyFull(getMinTileY(), tileHeight) + getTileGridYOffset() != getMinY()) return "tileY";
        return null;
    }

    /**
     * Returns a string representation of this image for debugging purpose.
     * This string representation may change in any future <abbr>SIS</abbr> version.
     *
     * @return a string representation of this image for debugging purpose only.
     */
    @Override
    public String toString() {
        return Summarizer.toString(this);
    }

    /*
     * Note on `equals(Object)` and `hashCode()` methods:
     *
     * Do not provide base implementation for those methods, because they can only be incomplete and it is too easy
     * to forget to override those methods in subclasses. Furthermore, we should override those methods only in final
     * classes that are read-only images. Base classes of potentially writable images should continue to use identity
     * comparisons, especially when some tiles have been acquired for writing and not yet released at the time the
     * `equals(Object)` method is invoked.
     */
}
