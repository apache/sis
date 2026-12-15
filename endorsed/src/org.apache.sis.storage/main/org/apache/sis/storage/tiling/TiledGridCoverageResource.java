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
package org.apache.sis.storage.tiling;

import java.util.List;
import java.util.Arrays;
import java.util.Objects;
import java.util.Collection;
import java.util.Spliterator;
import java.util.Optional;
import java.util.OptionalInt;
import java.lang.reflect.Array;
import java.awt.Dimension;
import java.awt.image.DataBuffer;
import java.awt.image.ColorModel;
import java.awt.image.SampleModel;
import java.awt.image.BandedSampleModel;
import java.awt.image.ComponentSampleModel;
import java.awt.image.IndexColorModel;
import java.awt.image.Raster;
import java.awt.image.RenderedImage;
import java.awt.image.RasterFormatException;
import org.opengis.util.GenericName;
import org.opengis.util.NameFactory;
import org.apache.sis.coverage.Domain;
import org.apache.sis.coverage.SampleDimension;
import org.apache.sis.coverage.grid.GridCoverage;
import org.apache.sis.coverage.grid.GridCoverage2D;
import org.apache.sis.coverage.grid.GridCoverageProcessor;
import org.apache.sis.coverage.grid.GridDerivation;
import org.apache.sis.coverage.grid.GridExtent;
import org.apache.sis.coverage.grid.GridGeometry;
import org.apache.sis.coverage.grid.GridRoundingMode;
import org.apache.sis.coverage.grid.PixelInCell;
import org.apache.sis.coverage.internal.shared.RangeArgument;
import org.apache.sis.image.DataType;
import org.apache.sis.image.ImageLayout;
import org.apache.sis.image.internal.shared.ColorModelFactory;
import org.apache.sis.image.internal.shared.ImageUtilities;
import org.apache.sis.storage.Resource;
import org.apache.sis.storage.AbstractGridCoverageResource;
import org.apache.sis.storage.DataStoreException;
import org.apache.sis.storage.RasterLoadingStrategy;
import org.apache.sis.storage.event.StoreListeners;
import org.apache.sis.storage.base.StoreUtilities;
import org.apache.sis.measure.NumberRange;
import org.apache.sis.util.ArraysExt;
import org.apache.sis.util.ArgumentChecks;
import org.apache.sis.util.resources.Errors;
import org.apache.sis.util.internal.shared.Numerics;
import org.apache.sis.util.collection.BackingStoreException;
import org.apache.sis.util.collection.Containers;
import org.apache.sis.util.collection.ListOfUnknownSize;
import org.apache.sis.util.collection.WeakValueHashMap;
import org.apache.sis.util.iso.DefaultNameFactory;

// Specific to the geoapi-3.1 and geoapi-4.0 branches:
import org.opengis.coverage.CannotEvaluateException;


/**
 * Base class of grid coverage resources that store data in <var>n</var>-dimensional tiles.
 * Subclasses need to implement the following methods:
 *
 * <ul>
 *   <li>{@link #getDomain()}</li>
 *   <li>{@link #getSampleDimensions()}</li>
 *   <li>{@link #getTileSize()}</li>
 *   <li>{@link #getSampleModel(int[])} (optional but recommended)</li>
 *   <li>{@link #getColorModel(int[])} (optional but recommended)</li>
 *   <li>{@link #read(Subset)}</li>
 * </ul>
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 *
 * @since SIS 1.7
 */
public abstract class TiledGridCoverageResource extends AbstractGridCoverageResource implements TiledResource {
    /**
     * Number of dimensions in a two-dimensional slice of data represented as a rendered image.
     * This constant can be used for making easier to identify codes where a two-dimensional slice is assumed.
     */
    protected static final int BIDIMENSIONAL = 2;

    /**
     * A key in the {@link #rasters} cache of tiles.
     * Each key shall be unique within its enclosing {@link TiledGridCoverageResource} instance.
     */
    static final class CacheKey {
        /** Index in a row-major array of tiles. */ private final long   indexInTileVector;
        /** Bands in strictly increasing order.  */ private final int[]  includedBands;
        /** Subsampling factors at read time.    */ private final long[] subsampling;
        /** Remainder of subsampling divisions.  */ private final long[] subsamplingOffsets;

        /** Creates a key with given arrays hold be reference (no copy). */
        CacheKey(final long indexInTileVector, final int[] includedBands,
                 final long[] subsampling, final long[] subsamplingOffsets)
        {
            this.indexInTileVector  = indexInTileVector;
            this.includedBands      = includedBands;
            this.subsampling        = subsampling;
            this.subsamplingOffsets = subsamplingOffsets;
        }

        /** Returns a hash-code value for this key. */
        @Override public int hashCode() {
            return Long.hashCode(indexInTileVector)
                    +   73 * Arrays.hashCode(includedBands)
                    + 1063 * Arrays.hashCode(subsampling)
                    + 7919 * Arrays.hashCode(subsamplingOffsets);
        }

        /** Compares this key with the given object for equality. */
        @Override public boolean equals(final Object obj) {
            if (obj instanceof CacheKey) {
                final CacheKey other = (CacheKey) obj;
                return indexInTileVector == other.indexInTileVector
                        && Arrays.equals(includedBands,      other.includedBands)
                        && Arrays.equals(subsampling,        other.subsampling)
                        && Arrays.equals(subsamplingOffsets, other.subsamplingOffsets);
            }
            return false;
        }
    }

    /**
     * All tiles loaded by any {@link TiledGridCoverage} created from this resource.
     * Keys contains tile indices in a row-major array of tiles.
     * For each value, the {@link Raster#getMinX()} and {@code minY} values
     * can be anything, depending which {@link TiledGridCoverageResource} was first to load the tile.
     *
     * @see #clearCache()
     * @see TiledGridCoverage#rasters
     * @see TiledGridCoverage.AOI#getCachedTile()
     */
    private final WeakValueHashMap<CacheKey, Raster> rasters = new WeakValueHashMap<>(CacheKey.class);

    /**
     * Whether all tiles should be loaded at {@code read(…)} method call or deferred to a later time.
     * This field is initially {@code null} and is initialized to its default value only when needed.
     *
     * @see #getLoadingStrategy()
     * @see #setLoadingStrategy(RasterLoadingStrategy)
     */
    private RasterLoadingStrategy loadingStrategy;

    /**
     * The tile matrix sets, created when first requested.
     *
     * @see #getTileMatrixSets()
     */
    private Collection<TileMatrixSet> tileMatrixSets;

    /**
     * Grid geometry with the addition of a default resolution if the latter was missing.
     * In the normal situation where this {@code TiledGridCoverageResource} is georeferenced,
     * the value of this field should be identical to the value returned by {@link #getDomain()}.
     * However, if the latter has no resolution, no transform and no <abbr>CRS</abbr>, then this field
     * is set to a grid geometry with a resolution of 1. The corresponding "grid to <abbr>CRS</abbr>"
     * (an identity transform) is added only if an engineering <abbr>CRS</abbr> for the grid can be built.
     *
     * @see #getDomainWithDefaults()
     */
    private GridGeometry gridGeometryWithDefaults;

    /**
     * Zero-based index of the pyramid level of this grid coverage resource.
     * This is not used directly by this class, but this information is stored
     * for providing it to {@link TileReadEvent.Context#pyramidLevel}.
     *
     * @see TileReadEvent#getPyramidLevel()
     */
    private int pyramidLevel;

    /**
     * The dimension of the grid which is mapped to the <var>x</var> axis (column indexes) in rendered images.
     * This value is used, directly or indirectly, at {@link Subset} creation time. The default value is 0.
     */
    private int xDimension;

    /**
     * The dimension of the grid which is mapped to the <var>y</var> axis (row indexes) in rendered images.
     * This value is used, directly or indirectly, at {@link Subset} creation time. The default value is 1.
     */
    private int yDimension;

    /**
     * Creates a new resource.
     *
     * @param  parent  the parent resource, or {@code null} if none.
     */
    protected TiledGridCoverageResource(final Resource parent) {
        super(parent);
        yDimension = 1;
    }

    /**
     * Returns whether a resource with the given extent contains more than one tile.
     *
     * @param  extent  value of {@code getDomain().getExtent()}.
     * @return whether a resource with the given extent contains more than one tile.
     * @throws DataStoreException if an error occurred while fetching the tile size.
     */
    private boolean isTiled(final GridExtent extent) throws DataStoreException {
        final int[] tileSize = getTileSize();
        for (int i = Math.min(tileSize.length, extent.getDimension()); --i >= 0;) {
            if (extent.getSize(i) > tileSize[i]) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the size of tiles in the grid coverages read by this resource.
     * The length of the returned array is the number of dimensions,
     * which must be {@value #BIDIMENSIONAL} or greater.
     *
     * @return the size of tiles (in pixels) in the {@link RenderedImage}s created by this resource.
     * @throws DataStoreException if an error occurred while fetching the tile size.
     */
    protected abstract int[] getTileSize() throws DataStoreException;

    /**
     * Returns the number of sample values in an indivisible element of a tile.
     * An element is a primitive type such as {@code byte}, {@code int} or {@code float}.
     * This value is usually 1 when each sample value is stored in a separated element.
     * However, in multi-pixels packed sample model (e.g. bilevel image with 8 pixels per byte),
     * it is difficult to start reading an image at <var>x</var> location other than a byte boundary.
     * By declaring an "atom" size of 8 sample values in dimension 0 (<var>x</var>), the {@link Subset}
     * constructor will ensure that the sub-region to read starts at a byte boundary when reading a bilevel image.
     *
     * <p>The default implementation returns the {@linkplain TiledGridCoverage#getPixelsPerElement()
     * number of pixels per data element} for dimension 0 and returns 1 for all other dimensions.</p>
     *
     * @param  dim  the dimension: 0 for <var>x</var>, 1 for <var>y</var>, <i>etc.</i>
     * @return indivisible number of sample values to read in the specified dimension. Must be ≥ 1.
     *         This is in units of sample values (may be bits, bytes, floats, <i>etc</i>).
     * @throws DataStoreException if an error occurred while fetching the sample model.
     */
    protected int getAtomSize(final int dim) throws DataStoreException {
        return (dim == 0) ? TiledGridCoverage.getPixelsPerElement(getSampleModel(null)) : 1;
    }

    /**
     * Returns whether this resource can read a tiled image as if the tiles had the specified size.
     * This method is invoked when {@code TiledGridCoverageResource} wishes to create an image with
     * tiles that are larger or smaller than the real tile size returned by {@link #getTileSize()}.
     * A return value of {@code true} means that the subclass can use the given tile size easily.
     * It is the case, for example, if the subclass delegates its work to another library such as
     * <abbr>GDAL</abbr> which answers to arbitrary requests with its own tile management.
     * If this method returns {@code false}, then {@code TiledGridCoverageResource} may
     * try a different tile size or use a fallback simulating the desired tiling.
     *
     * <h4>Tile size amendment</h4>
     * If the subclass does not support exactly the given size but would support a slightly different size,
     * then this method can modify the given {@code virtualTileSize} array in-place and return {@code true}.
     * The updated values will be used by the caller as the new virtual tile size.
     *
     * <p><b>Use cases:</b>
     * {@code TiledGridCoverageResource} may want to read many tiles as if they were a single tile.
     * Such coalescing can be useful for avoiding that a read operation produces tiles that become
     * too small after subsampling. In such case, virtual tile sizes are larger than real tile sizes.</p>
     *
     * <p>Conversely, {@code TiledGridCoverageResource} may want to apply an artificial tiling on an untiled image,
     * or re-tile an image having unreasonably large tiles (with "unreasonable" defined by an arbitrary threshold).
     * This is done by using a virtual tile size which is smaller than the {@linkplain #getTileSize() real tile size}.
     * Note that this artificial tiling is applied only if the {@linkplain #getLoadingStrategy() loading strategy} is
     * {@link RasterLoadingStrategy#AT_GET_TILE_TIME} or, to a lesser extent, {@code AT_RENDER_TIME}.</p>
     *
     * <p><b>Note for implementers:</b>
     * Except in untiled cases, {@link TiledGridCoverage} aligns the {@link GridExtent}s requested by users
     * on the boundaries of {@linkplain #getTileSize() real tiles}, not on the boundaries of virtual tiles.
     * Therefore, a subclass should return {@code true} for arbitrary virtual tile sizes only if that subclass
     * can read fractions of the areas covered by real tiles and assemble these areas in a single {@link Raster}.
     * If the subclass can assemble only whole real tiles, then this method should accept only virtual tile sizes
     * that are multiple of the real tile size.</p>
     *
     * <p>This method is not invoked for the values returned by {@link #getTileSize()}.
     * It may not be invoked neither for untiled image.
     * Therefore, this method does not need to handle those special cases.
     * The default implementation unconditionally returns {@code false}.</p>
     *
     * @param  virtualTileSize  the size of virtual tiles. Can be amended in-place.
     * @return whether this resource can pretend that tiles have the given size.
     * @throws DataStoreException if an error occurred while verifying the tile size.
     *
     * @see #getTileSize()
     * @see Subset#getVirtualTileSize(int)
     * @see Subset#createCoverage()
     */
    protected boolean supportsVirtualTileSize(long[] virtualTileSize) throws DataStoreException {
        return false;
    }

    /**
     * Returns {@code true} if the reader can load truncated tiles. Truncated tiles may happen in the
     * last row and last column of a tile matrix when the image size is not a multiple of the tile size.
     * Some file formats, such as GeoTIFF, unconditionally store full tiles, in which case this method
     * should return {@code false}. At the opposite, some implementations, such as <abbr>GDAL</abbr>,
     * accept only requests over the valid area, in which case this method should return {@code true}.
     *
     * <p>The {@code suggested} argument is a value computed by the caller based on common usages.
     * The default implementation of {@link TiledGridCoverage} suggests {@code true}
     * if the read operation is inside a single big tile, or {@code false} otherwise.
     * The default implementation of this method returns {@code suggested} unchanged.</p>
     *
     * <p>Note that even for subclasses that generally do not support the reading of truncated tiles,
     * it is often safe to return {@code true} for the last dimension (for example, <var>y</var> in a
     * two-dimensional image), because there is no data after that dimension.
     * Therefore, it is often safe to stop the reading process in that dimension.
     *
     * @param  dim        the dimension: 0 for <var>x</var>, 1 for <var>y</var>, <i>etc.</i>
     * @param  suggested  suggested response to return (see above heuristic rules).
     * @return whether the reader can load truncated tiles along the specified dimension.
     */
    protected boolean canReadTruncatedTiles(int dim, boolean suggested) {
        return suggested;
    }

    /**
     * Returns {@code true} if the reader can load only the requested bands and skip the other bands,
     * or {@code false} if the reader must load all bands. This value controls the amount of data to
     * be loaded by {@link #read(GridGeometry, int...)}:
     *
     * <ul class="verbose">
     *   <li>If {@code false}, then {@link TiledGridCoverage#model} will expect the same {@link DataBuffer}
     *       than the one expected by the {@linkplain #getSampleModel(int[]) sample model of this resource}.
     *       All bands will be loaded but the coverage sample model will ignore the bands that were not
     *       enumerated in the {@code range} argument. This strategy is convenient when skipping bands
     *       at reading time is difficult.</li>
     *   <li>If {@code true}, then {@link TiledGridCoverage#model} will have its band indices and bit masks
     *       "compressed" for making them consecutive. For example if the {@code range} argument specifies that
     *       the bands to read are {1, 3, 4, 6}, then after "compression" band indices become {0, 1, 2, 3}.
     *       This strategy is efficient when the reader is capable to skip bands at reading time.</li>
     * </ul>
     *
     * <p>The default implementation returns {@code true} if the sample model is a {@link ComponentSampleModel}
     * and {@code false} in all other cases, because skipping bands in a packed sample model is more difficult
     * to implement.</p>
     *
     * @return {@code true} if the reader can load only the requested bands and skip other bands, or
     *         {@code false} if the reader needs to load all bands regardless the {@code range} subset.
     * @throws DataStoreException if an error occurred while fetching the sample model.
     *
     * @see RangeArgument#select(SampleModel, boolean)
     */
    protected boolean canSeparateBands() throws DataStoreException {
        return getSampleModel(null) instanceof ComponentSampleModel;
    }

    /**
     * Returns the Java2D sample model describing pixel type and layout for the specified bands.
     * The raster size shall be the two first dimensions of the {@linkplain #getTileSize() tile size}.
     * This is the size of tiles as stored in the resource, i.e. ignoring sub-sampling.
     *
     * <p>If the {@code bands} argument is {@code null}, then this method <em>shall</em> return the sample model
     * for all bands and cannot return {@code null}. If the {@code bands} argument is non-null, then this method
     * <em>may</em> compute the sample model for the specified bands, or return {@code null} for instructing the
     * caller to derive the sample model from {@code getSampleModel(null)}.</p>
     *
     * <p><b>Implementation note:</b>
     * The default implementation creates a sample model compatible with the {@linkplain #getColorModel(int[])
     * color model} if available, or otherwise defaults to a {@link BandedSampleModel} which stores samples as
     * floating point values. This is okay for prototyping, but it is recommended to override this method with
     * a simple model that better matches the data. A simple implementation can be as below:</p>
     *
     * {@snippet lang="java" :
     *     private SampleModel sampleModel;
     *
     *     @Override
     *     protected SampleModel getSampleModel(int[] bands) throws DataStoreException {
     *         if (bands != null) {
     *             return null;
     *         }
     *         synchronized (getSynchronizationLock()) {
     *             if (sampleModel == null) {
     *                 sampleModel = ...;   // Compute and cache, because requested many times.
     *             }
     *             return sampleModel;
     *         }
     *     }
     *     }
     *
     * @param  bands  indices (not necessarily in increasing order) of desired bands, or {@code null} for all bands.
     * @return the sample model for tiles at full resolution with the specified bands.
     *         Shall be non-null if {@code bands} is null (i.e. the caller is requesting the main sample model).
     * @throws DataStoreException if an error occurred during sample model construction.
     */
    protected SampleModel getSampleModel(final int[] bands) throws DataStoreException {
        final int[] tileSize = getTileSize();
        final int width  = tileSize[xDimension];
        final int height = tileSize[yDimension];
        final ColorModel colors = getColorModel(bands);
        if (colors != null) {
            return colors.createCompatibleSampleModel(width, height);
        }
        int numBands = (bands != null) ? bands.length : getSampleDimensions().size();
        return new BandedSampleModel(DataBuffer.TYPE_FLOAT, width, height, numBands);
    }

    /**
     * Returns the Java2D color model for rendering images, or {@code null} if none.
     * The color model shall be compatible with the sample model returned by {@link #getSampleModel(int[])}.
     *
     * <p>The default implementation returns a gray scale color model if there is only one band
     * to show and the range of the {@linkplain #getSampleDimensions() sample dimension} is known.
     * OTherwise, this method returns {@code null}.
     * This is okay for prototyping, but it is recommended to override.</p>
     *
     * @param  bands  indices (not necessarily in increasing order) of desired bands, or {@code null} for all bands.
     * @return a color model compatible with {@link #getSampleModel(int[])}, or {@code null} if none.
     * @throws DataStoreException if an error occurred during color model construction.
     */
    protected ColorModel getColorModel(final int[] bands) throws DataStoreException {
        final List<SampleDimension> sd = getSampleDimensions();
        if ((bands != null && bands.length == 1) || sd.size() == 1) {
            NumberRange<?> range = sd.get((bands != null) ? bands[0] : 0).getSampleRange().orElse(null);
            if (range != null) {
                final double min = range.getMinDouble();
                final double max = range.getMaxDouble();
                if (Double.isFinite(min) && Double.isFinite(max)) {
                    return ColorModelFactory.createGrayScale(DataBuffer.TYPE_FLOAT, 1, 0, min, max);
                }
            }
        }
        return null;
    }

    /**
     * Returns the values to use for filling empty spaces in rasters, with one value per band.
     * The returned array can be {@code null} if there is no fill value, or if the fill values
     * are not different than zero, or are not valid for the image data type.
     *
     * <p>Fill values are used when a tile contains less pixels than expected.
     * A null array is a shortcut for skipping the filling of new tiles,
     * because new tiles are already initialized with zero values by default.</p>
     *
     * <p>The default implementation returns an array of {@link DataType#fillValue()} except
     * for the {@linkplain IndexColorModel#getTransparentPixel() transparent pixel} if any.
     * If the array would contain only zero values, the default implementation returns null.</p>
     *
     * @param  bands  indices (not necessarily in increasing order) of desired bands, or {@code null} for all bands.
     * @return the value to use for filling empty spaces in each band, or {@code null} for defaulting to zero.
     * @throws DataStoreException if an error occurred while fetching filling information.
     */
    protected Number[] getFillValues(final int[] bands) throws DataStoreException {
        final SampleModel model = getSampleModel(bands);
        final var dataType = DataType.forBands(model);
        IndexColorModel icm = null;
check:  if (dataType.isInteger()) {
            final ColorModel colors = getColorModel(bands);
            if (colors instanceof IndexColorModel) {
                icm = (IndexColorModel) colors;
                if (icm.getTransparentPixel() > 0) {
                    break check;
                }
            }
            return null;
        }
        final Number fill = dataType.fillValue();
        final var fillValues = (Number[]) Array.newInstance(fill.getClass(), model.getNumBands());
        Arrays.fill(fillValues, fill);
        if (icm != null) {
            fillValues[ImageUtilities.getVisibleBand(icm)] = icm.getTransparentPixel();
        }
        return fillValues;
    }

    /**
     * Returns the preferred resolutions (in units of <abbr>CRS</abbr> axes) for read operations in this data store.
     * The list elements are ordered from coarsest (largest numerical values) to finest (smallest numerical values).
     *
     * <p>The default implementation uses information in the first element returned by {@link #getPyramids()}.
     * It is generally easier for subclasses to override {@link #getPyramids()} instead of this method.</p>
     *
     * <p>This returned list may defer the calculations of resolutions until first requested.
     * If a {@link DataStoreException} occurs during the invocation of a {@link List} method,
     * the exception will be wrapped in a {@link BackingStoreException}.</p>
     *
     * @return resolutions at all levels in the default pyramid.
     * @throws DataStoreException if an error occurred while fetching the resolution.
     */
    @Override
    @SuppressWarnings("ReturnOfCollectionOrArrayField")
    public List<double[]> getAvailableResolutions() throws DataStoreException {
        synchronized (getSynchronizationLock()) {
            final Pyramid pyramid = Containers.peekFirst(getPyramids());
            if (pyramid == null) {
                return super.getAvailableResolutions();
            }
            return new ListOfUnknownSize<double[]>() {
                /** Returns characteristics of this collection as a combination of {@code Spliterator} bits. */
                @Override protected int characteristics() {
                    return super.characteristics() | Spliterator.NONNULL;
                }

                /** Returns the {@link #size()} value if it is already known, or empty if the size is still unknown. */
                @Override protected OptionalInt sizeIfKnown() {
                    return pyramid.numberOfLevels();
                }

                /** Returns {@code true} if the given index is valid for this list. */
                @Override protected boolean isValidIndex(final int level) {
                    try {
                        return pyramid.forPyramidLevel(level) != null;
                    } catch (DataStoreException e) {
                        throw new BackingStoreException(e);
                    }
                }

                /** Returns the element at the specified index. */
                @Override public double[] get(final int level) {
                    try {
                        TiledGridCoverageResource c = pyramid.forPyramidLevel(level);
                        if (c != null) {
                            return c.getDomainWithDefaults().getResolution(false);
                        }
                    } catch (DataStoreException e) {
                        throw new BackingStoreException(e);
                    }
                    throw new IndexOutOfBoundsException(level);
                }
            };
        }
    }

    /**
     * Returns the collection of all available tile matrix sets in this resource.
     * The returned collection typically contains exactly one instance,
     * which describes a pyramid in the same <abbr>CRS</abbr> as this Grid Coverage Resource.
     *
     * <p>The default implementation uses the information provided by {@link #getPyramids()}
     * for creating default {@link TileMatrixSet} instances.
     * It is generally easier for subclasses to override {@link #getPyramids()} instead of this method.</p>
     *
     * @return all available {@link TileMatrixSet} instances, or an empty collection if none.
     * @throws DataStoreException if an error occurred while fetching the tile matrix sets.
     */
    @Override
    @SuppressWarnings("ReturnOfCollectionOrArrayField")     // The collection is unmodifiable.
    public Collection<? extends TileMatrixSet> getTileMatrixSets() throws DataStoreException {
        synchronized (getSynchronizationLock()) {
            if (tileMatrixSets == null) {
                final List<Pyramid> pyramids = getPyramids();
                final int n = pyramids.size();
                if (n != 0) {   // For avoiding an index out of bounds in call to `get(0)`.
                    final var sets = new TileMatrixSet[n];
                    final GenericName scope = getIdentifier().orElseGet(
                                () -> pyramids.get(0).nameFactory().createLocalName(null, listeners.getSourceName()));
                    final var processor = new GridCoverageProcessor();
                    for (int i=0; i<n; i++) {
                        sets[i] = new ImagePyramid(scope, pyramids.get(i), processor, listeners.getLocale());
                    }
                    tileMatrixSets = List.of(sets);
                } else {
                    tileMatrixSets = List.of();
                }
            }
            return tileMatrixSets;
        }
    }

    /**
     * Parameters that describe the resource subset to be accepted by the {@link TiledGridCoverage} constructor.
     * Instances of this class are created by {@linkplain #describeSubset a factory method} and are short-lived,
     * only for transferring information from {@link TiledGridCoverageResource} to {@link TiledGridCoverage}.
     * This class does not perform <abbr>I/O</abbr> operations.
     *
     * @see #describeSubset(GridGeometry, int[])
     * @see TiledGridCoverage#TiledGridCoverage(Subset)
     */
    public class Subset {
        /**
         * The full size of the coverage in the enclosing {@link TiledGridCoverageResource}.
         * This is taken from {@link #getDomain()} and does not take sub-sampling in account.
         */
        final GridExtent sourceExtent;

        /**
         * The area to read in unit of the full coverage (without subsampling).
         * This is the intersection between user-specified domain and enclosing
         * {@link TiledGridCoverageResource} domain, expanded to an integer number of chunks or tiles.
         * A chunk size is usually a tile size, but not necessarily as there is other
         * criteria to take in account such as "atom" size and subsampling.
         */
        final GridExtent readExtent;

        /**
         * The sub-region extent, <abbr>CRS</abbr> and conversion from cell indices to <abbr>CRS</abbr>.
         * This is the domain of the grid coverage to create. The <abbr>CRS</abbr> of this domain is the
         * <abbr>CRS</abbr> of the {@linkplain #getDomain() base grid geometry}, or a subset of it.
         *
         * <p>This value is derived from the {@code domain} argument given to the constructor,
         * but is not necessarily identical since it has been converted to the <abbr>CRS</abbr>
         * of the base grid geometry.</p>
         *
         * @see GridCoverage#getDomain()
         */
        public final GridGeometry domain;

        /**
         * Sample dimension for each image band, in the order requested by the user.
         * The size of this list is the number of bands in the rendered image.
         * This is the sample dimensions of the grid coverage to create.
         *
         * @see GridCoverage#getSampleDimensions()
         */
        public final List<? extends SampleDimension> ranges;

        /**
         * Indices of {@link TiledGridCoverageResource} bands which have been retained for inclusion
         * in the {@link TiledGridCoverage} to construct, in strictly increasing order.
         * An "included" band is stored in memory but not necessarily visible to the user,
         * because the {@link SampleModel} can be configured for ignoring some bands.
         * This array is {@code null} if all bands shall be included.
         *
         * <p>If the user specified bands out of order, the change of band order is taken in
         * account by the {@link #modelForBandSubset}. This {@code includedBands} array does
         * not apply any change of order for making sequential readings easier.</p>
         *
         * <p>This array is {@code null} if all bands shall be included in resource order.
         * If this array is non-null, then the size of this list should be equal to {@link #ranges} list size.
         * However, bands are not necessarily in the same order: the order of bands in the {@code ranges} list
         * is the order specified by user, while {@code includedBands} is always in increasing index order for
         * efficiency reasons.</p>
         *
         * @see TiledGridCoverage#includedBands
         */
        final int[] includedBands;

        /**
         * The bands in the order they were requested, or {@code null} if all bands shall be included.
         * This is the same content as {@link #includedBands} but potentially in a different order.
         */
        final int[] requestedBands;

        /**
         * Coordinate conversion from subsampled grid to the grid at full resolution.
         * This array contains the factors by which to divide {@link TiledGridCoverageResource}
         * cell coordinates in order to obtain {@link TiledGridCoverage} cell coordinates.
         */
        final long[] subsampling;

        /**
         * Remainder of the divisions of {@link TiledGridCoverageResource} cell coordinates by subsampling factors.
         */
        final long[] subsamplingOffsets;

        /**
         * Size of tiles (or chunks) in to read from the resource, ignoring sub-sampling.
         * May be a virtual tile size (i.e., tiles larger than the tiles in the file)
         * if the resource can easily coalesce many tiles in a single read operation.
         * Conversely, it may also be smaller than the real tile size if the subset
         * is effectively untiled (the requested region covers a single tile).
         *
         * @see #getTileSize()
         * @see TiledGridCoverage#virtualTileSize
         */
        final long[] virtualTileSize;

        /**
         * Whether an artificial tiling has been requested. It may happen if the grid coverage
         * of the resource is untiled or has unreasonably large tiles.
         *
         * @see ImageLayout#MAX_TILE_SIZE
         */
        private final boolean applyArtificialTiling;

        /**
         * The sample model for the bands to read (not the full set of bands in the resource).
         * The width is {@code tileSize[xDimension]} and the height it {@code tileSize[yDimension]},
         * i.e. subsampling is <strong>not</strong> applied.
         */
        final SampleModel modelForBandSubset;

        /**
         * The color model for the bands to read (not the full set of bands in the resource).
         * May be {@code null} if the color model could not be created.
         */
        final ColorModel colorsForBandSubset;

        /**
         * Values to use for filling empty spaces in rasters, or {@code null} if none,
         * not different than zero or not valid for the target data type.
         */
        final Number[] fillValues;

        /**
         * Whether all tiles should be read immediately at {@code resource.read(…)} method call.
         * If {@code false}, reading will be deferred at image rendering time or at tile get time.
         */
        private final boolean loadAtReadTime;

        /**
         * The backing coverage created by {@link #createCoverage()}, or {@code null} if none.
         * This coverage implements {@link RasterLoadingStrategy#AT_GET_TILE_TIME} natively,
         * and simulates {@link RasterLoadingStrategy#AT_RENDER_TIME} if requested
         * (which is also a deferred loading strategy).
         */
        private TiledGridCoverage deferredCoverage;

        /**
         * Cache to use for tiles loaded by the {@link TiledGridCoverage}.
         * It is a reference to {@link TiledGridCoverageResource#rasters} if shareable.
         */
        final WeakValueHashMap<CacheKey, Raster> cache;

        /**
         * The listeners of the resource at level 0.
         */
        StoreListeners listenersOfLevel0;

        /**
         * Creates parameters for the given domain and range.
         * The {@code domain} and {@code range} arguments given to this constructor
         * are the arguments given to the {@link #read(GridGeometry, int...)} method.
         * Instances are created by {@link #describeSubset(GridGeometry, int[])}.
         *
         * <h4>Changes of tile size</h4>
         * The {@code tilingPreferences} argument is a hint used for choosing a virtual tile size.
         * Virtual tiles may be used when the {@linkplain #getTileSize() real tile size} seems sub-optimal.
         * For example, the tile may be unreasonably large (with "reasonably" defined by an arbitrary threshold),
         * This case typically happens with large untiled images, where the whole image appears as a single tile.
         * Depending on the {@linkplain #getLoadingStrategy() loading strategy}, requesting even a small sub-region
         * may cause the reading of the whole tile, which may be slow or cause {@link OutOfMemoryError}.
         * A virtual tile size may also be used if, on the contrary, the tiles would become too small
         * after the subsampling implied by the {@code domain} argument has been applied.
         * In the latter case, tile coalescing may be desirable.
         *
         * <p>If the {@code tilingPreferences} argument is non-null, this constructor will use it
         * for deriving a virtual tile size from the {@linkplain #getTileSize() real tile size}.
         * If the virtual tile size {@linkplain #supportsVirtualTileSize(long[]) is supported},
         * it will be used by {@link TiledGridCoverage}. Otherwise, the real tile size is used.</p>
         *
         * <p>If the {@code tilingPreferences} argument is null, this constructor does not derive
         * a virtual tile size. The real tile size is unconditionally used.</p>
         *
         * <p>It is okay to specify {@link ImageLayout#DEFAULT} for the {@code tilingPreferences} argument.
         * It is not necessary to tune the {@linkplain ImageLayout#getPreferredTileSize() preferred tile size}
         * property because it is used only for targeting an order of magnitude when coalescing or dividing tiles.
         * Note: the preferred size is the desired order of magnitude <em>after</em> subsampling has been applied.</p>
         *
         * @param  domain  the domain argument specified by user in a call to {@code GridCoverageResource.read(…)}.
         * @param  range   the range  argument specified by user in a call to {@code GridCoverageResource.read(…)}.
         * @param  tilingPreferences  provider of tile size suggestions, or {@code null} if none.
         *
         * @throws ArithmeticException if pixel indices exceed 64 bits integer capacity.
         * @throws DataStoreException if a call to {@link TiledGridCoverageResource} method failed.
         * @throws RasterFormatException if the sample model is not recognized.
         * @throws IllegalArgumentException if an error occurred in an operation
         *         such as creating the {@code SampleModel} subset for selected bands.
         *
         * @see #describeSubset(GridGeometry, int[])
         */
        @SuppressWarnings("LocalVariableHidesMemberVariable")
        protected Subset(GridGeometry domain, final int[] range, final ImageLayout tilingPreferences)
                throws DataStoreException
        {
            // Validate argument first, before more expensive computations.
            List<SampleDimension> ranges = getSampleDimensions();
            final RangeArgument rangeIndices = RangeArgument.validate(ranges.size(), range, listeners);
            /*
             * Normally, the number of dimensions of `tileSize` should be equal to the number of dimensions
             * of the grid geometry (determined by its `GridExtent`). However, we are tolerant to situation
             * where `TiledGridCoverageResource` extent is two dimensional but the CRS is three-dimensional.
             * This is not recommended, but can happen with GeoTIFF for example. What to do with the extra
             * dimension is unclear (the GeoTIFF specification itself said nothing), so we just ignore it.
             */
            final int[] tileSize = getTileSize();
            final int dimension = tileSize.length;          // May be shorter than the grid geometry dimension.
            GridGeometry gridGeometry = getDomainWithDefaults();
            if ((domain == null || domain.getDimension() == dimension) && gridGeometry.getDimension() > dimension) {
                gridGeometry = gridGeometry.selectDimensions(ArraysExt.range(0, dimension));
            }
            sourceExtent = gridGeometry.getExtent();
            boolean sharedCache = true;
            if (domain == null) {
                domain             = gridGeometry;
                readExtent         = sourceExtent;
                subsamplingOffsets = new long[dimension];
                subsampling        = new long[dimension];
                Arrays.fill(subsampling, 1);
            } else {
                /*
                 * If an area of interest has been specified, we may need to expand it to an integer number of tiles.
                 * But we do not need to do that if the image is untiled; it is okay to read only a sub-region of the
                 * single tile. We disable the "integer number of tiles" restriction by setting the tile size to 1.
                 * Note that it is possible to disable this restriction in a single dimension, typically the X one
                 * when reading a TIFF image using strips instead of tiles.
                 */
                final var chunkSize = new int [dimension];
                final var maxSubsmp = new long[dimension];
                for (int i=0; i < dimension; i++) {
                    final int atomSize = getAtomSize(i);
                    int span = tileSize[i];
                    if (span >= sourceExtent.getSize(i)) {
                        span = atomSize;
                        sharedCache = false;
                    }
                    /*
                     * We put no restriction on the maximum subsampling if subsamplig can occur anywhere
                     * ("atome size" of 1) and disable subsampling otherwise for avoiding code complexity.
                     */
                    maxSubsmp[i] = (atomSize == 1) ? Long.MAX_VALUE : 1;
                    chunkSize[i] = (i == xDimension() || i == yDimension()) ? span : 1;
                }
                /*
                 * Build the domain in units of subsampled pixels, and get the same extent (`readExtent`)
                 * without subsampling, i.e. in units of cells of the original grid resource.
                 */
                final GridDerivation request = gridGeometry.derive()
                            .pointsToInclude(PixelInCell.CELL_CENTER)       // For tight bounding box.
                            .chunkSize(chunkSize)
                            .maximumSubsampling(maxSubsmp)
                            .rounding(GridRoundingMode.ENCLOSING)
                            .subgrid(domain);
                /*
                 * Post-condition: we could have put `assert gridGeometry.contains(domain)` below,
                 * if it wasn't for the `chunkSize` argument which can make the result larger.
                 */
                domain     = request.build();
                readExtent = request.getIntersection();
                /*
                 * The grid extent may have more dimensions than the tile size because of cases such as GeoTIFF,
                 * which may declare a three-dimensional CRS despite the image being two-dimensional. We need to
                 * force an array length consistent with the length used in the above `(domain == null)` case,
                 * because those arrays as used in `TileGridCoverage.createCacheKey(…)`. Inconsistent lengths
                 * would cause the reader to not detect that a tile is available in the cache.
                 */
                subsampling        = ArraysExt.resize(request.getSubsampling(),        dimension);
                subsamplingOffsets = ArraysExt.resize(request.getSubsamplingOffsets(), dimension);
            }
            // Note: `loadingStrategy` may still be null if unitialized. The default is `AT_READ_TIME`.
            final RasterLoadingStrategy loadingStrategy = TiledGridCoverageResource.this.loadingStrategy;
            loadAtReadTime = (loadingStrategy == null || loadingStrategy == RasterLoadingStrategy.AT_READ_TIME);
            /*
             * Compute a virtual tile size, which may be bigger or smaller than the real tile size.
             * If a subsampling is applied, we will need to read larger tiles in order to get final
             * tiles of the desired size. Conversely if the tiles are too large, we should re-tile
             * them as smaller tiles for avoiding `OutOfMemoryError`.
             */
            if (tilingPreferences == null) {
                applyArtificialTiling = false;
                virtualTileSize = ArraysExt.copyAsLongs(tileSize);
            } else {
                final Dimension preferredTileSize = tilingPreferences.getPreferredTileSize();
                boolean applyArtificialTiling = false;
                virtualTileSize = new long[dimension];
                for (int i=0; i<dimension; i++) {
                    final int  size   = tileSize[i];
                    final long stride = subsampling[i];
                    final long expand = Math.max(1, stride / Math.max(1, size / sizeOf(preferredTileSize, i)));
                    final long extent = sourceExtent.getSize(i);
                    long  virtualSize = Math.min(Math.multiplyExact(expand, size), extent);
                    if (virtualSize / stride > ImageLayout.MAX_TILE_SIZE) {
                        // Tile is too large, even after subsampling.
                        if (i == xDimension || i == yDimension) {
                            applyArtificialTiling = !loadAtReadTime;
                        }
                    }
                    virtualTileSize[i] = virtualSize;
                }
                /*
                 * If the tiles are too large along the x or y axis, compute a smaller tile size.
                 * The new size will be either accepted directly by the resource or simulated with
                 * `ArtificiallyTiledImage` (created by the caller).
                 */
                if (applyArtificialTiling) {
                    final long rx = Math.multiplyExact(subsampling[xDimension], preferredTileSize.width);
                    final long ry = Math.multiplyExact(subsampling[yDimension], preferredTileSize.height);
                    final Dimension size = tilingPreferences
                            .withPreferredTileSize(new Dimension(Numerics.clamp(rx), Numerics.clamp(ry)))
                            .allowImageBoundsAdjustments(true)
                            .suggestTileSize(Numerics.clamp(Math.max(rx, virtualTileSize[xDimension])),
                                             Numerics.clamp(Math.max(ry, virtualTileSize[yDimension])));
                    virtualTileSize[xDimension] = size.width;
                    virtualTileSize[yDimension] = size.height;
                }
                /*
                 * If the resource does not accept the virtual tile size, we will need to either apply
                 * an artificial tiling for avoiding `OutOfMemoryError` or reset to the real tile size
                 * when there is not really bad consequence other than a lot of small tiles.
                 */
                if (supportsVirtualTileSize(virtualTileSize)) {
                    applyArtificialTiling = false;
                } else if (!applyArtificialTiling) {
                    for (int i=0; i<dimension; i++) {
                        virtualTileSize[i] = tileSize[i];
                    }
                }
                this.applyArtificialTiling = applyArtificialTiling;
            }
            /*
             * Get the bands selected by user in strictly increasing order of source band index.
             * If user has specified bands in a different order, that change of band order will
             * be handled by the `SampleModel`, not by the `includedBands` array.
             */
            int[]       requestedBands      = null;
            int[]       includedBands       = null;
            SampleModel modelForBandSubset  = null;
            ColorModel  colorsForBandSubset = null;
            boolean loadAllBands = rangeIndices.isIdentity();
            if (!loadAllBands) {
                ranges = List.of(rangeIndices.select(ranges));
                loadAllBands = !canSeparateBands();
                if (!loadAllBands) {
                    sharedCache = false;
                    if (!rangeIndices.hasAllBands) {
                        includedBands = new int[rangeIndices.getNumBands()];
                        for (int i=0; i<includedBands.length; i++) {
                            includedBands[i] = rangeIndices.getSourceIndex(i);
                        }
                        assert ArraysExt.isSorted(includedBands, true);
                    }
                    requestedBands = rangeIndices.getSelectedBands();
                    modelForBandSubset   = getSampleModel(requestedBands);
                    colorsForBandSubset  = getColorModel (requestedBands);
                }
            }
            if (modelForBandSubset == null) {
                modelForBandSubset = rangeIndices.select(getSampleModel(null), loadAllBands);
            }
            if (colorsForBandSubset == null) {
                colorsForBandSubset = rangeIndices.select(getColorModel(null));
            }
            /*
             * If the domain has no "grid to CRS" transform, set a default value
             */
            this.domain              = domain;
            this.ranges              = ranges;
            this.includedBands       = includedBands;
            this.requestedBands      = requestedBands;
            this.modelForBandSubset  = Objects.requireNonNull(modelForBandSubset);
            this.colorsForBandSubset = colorsForBandSubset;
            this.fillValues          = getFillValues(requestedBands);
            /*
             * All `TiledGridCoverage` instances can share the same cache if they read all tiles fully.
             * If they read only sub-regions or apply subsampling, then they will need their own cache.
             */
            cache = sharedCache ? rasters : new WeakValueHashMap<>(CacheKey.class);
            listenersOfLevel0 = listeners;
        }

        /**
         * Returns flags telling, for each dimension, whether the read region should be an integer number of tiles.
         * By default (when {@link #canReadTruncatedTiles(int, boolean)} is not overridden), the flags are set for
         * all dimensions except the ones where the region to read is smaller than the virtual tile size.
         * The latter case happens when reading an effectively untiled coverage
         * (when the requested region is inside a single tile).
         *
         * @param  subSize  tile size after subsampling.
         * @return a bitmask with the flag for the first dimension in the lowest bit.
         *
         * @see TiledGridCoverage#forceWholeTiles
         */
        final long forceWholeTiles(final int[] subSize) {
            long forceWholeTiles = 0;
            for (int i=0; i<subSize.length; i++) {
                if (!canReadTruncatedTiles(i, Math.multiplyExact(subsampling[i], subSize[i]) < virtualTileSize[i])) {
                    forceWholeTiles |= Numerics.bitmask(i);
                }
            }
            return forceWholeTiles;
        }

        /**
         * Returns the resource from which a coverage subset will be read.
         *
         * @return the enclosing resource.
         */
        public final TiledGridCoverageResource resource() {
            return TiledGridCoverageResource.this;
        }

        /**
         * Returns the number of dimensions of the grid.
         *
         * @return number of dimensions of the grid.
         */
        public final int getDimension() {
            return virtualTileSize.length;
        }

        /**
         * Returns the size of tiles (or chunks) to read from the resource, ignoring sub-sampling.
         * The virtual tile size may be larger or smaller than the {@linkplain #getTileSize() real tile size}
         * if the resource can easily coalesce many tiles in a single read operation,
         * or on the contrary if large tiles need to be divided into smaller tiles.
         *
         * @param  dimension  the dimension for which the virtual tile size is desired.
         * @return the size of tiles (in pixels) to read from the resource.
         * @throws IndexOutOfBoundsException if {@code dimension} is not between 0 inclusive and {@link #getDimension()} exclusive.
         *
         * @see #getTileSize()
         * @see #supportsVirtualTileSize(long[])
         */
        public final long getVirtualTileSize(final int dimension) {
            return virtualTileSize[dimension];
        }

        /**
         * Returns the size of the tiles in the rendered image to create.
         * This is the {@linkplain #getVirtualTileSize(int) virtual tile size}
         * with {@linkplain #getSubsampling(int) subsampling} applied and clipped to the image size.
         *
         * @param  dimension  the dimension for which the image tile size is desired.
         * @return the size of tiles (in pixels) of the image to create.
         * @throws IndexOutOfBoundsException if {@code dimension} is not between 0 inclusive and {@link #getDimension()} exclusive.
         */
        public final int getImageTileSize(final int dimension) {
            final long size = ((virtualTileSize[dimension] - 1) / subsampling[dimension]) + 1;
            final long extent = domain.getExtent().getSize(dimension);
            return Math.toIntExact(Math.min(size, extent));
        }

        /**
         * Returns the subsampling to apply along the specified dimension of the grid.
         * The returned value is guaranteed equal or greater than 1.
         *
         * @param  dimension  the dimension for which the subsampling is desired.
         * @return the subsampling to apply along the specified dimension.
         * @throws IndexOutOfBoundsException if {@code dimension} is not between 0 inclusive and {@link #getDimension()} exclusive.
         */
        public final long getSubsampling(final int dimension) {
            return subsampling[dimension];
        }

        /**
         * Returns the offset of the first cell to read along the specified dimension of the grid.
         * The value is guaranteed between 0 inclusive and {@code getSubsampling(i)} exclusive.
         * In the common case where no subsampling is applied, the offset is always zero.
         *
         * @param  dimension  the dimension for which the subsampling offset is desired.
         * @return offset of the first cell to read along the specified dimension of the grid.
         * @throws IndexOutOfBoundsException if {@code dimension} is not between 0 inclusive and {@link #getDimension()} exclusive.
         */
        public final long getSubsamplingOffset(final int dimension) {
            return subsamplingOffsets[dimension];
        }

        /**
         * Returns {@code true} if reading data in this subset will read contiguous values on the <var>x</var> axis.
         * This method returns {@code true} if all following conditions are met:
         *
         * <ul>
         *   <li>All bands will be read (ignoring change of band order
         *       because this change is handled by the sample model).</li>
         *   <li>There is no subsampling on the <var>x</var> axis.</li>
         * </ul>
         *
         * Note that the first criterion can often be relaxed when the sample model is an instance
         * of {@link BandedSampleModel}. This method does not check the sample model type.
         *
         * @return whether the values to read on a row are contiguous.
         */
        public final boolean isXContiguous() {
            return includedBands == null && subsampling[xDimension()] == 1;
        }

        /**
         * Returns dimension of the grid which is mapped to the <var>x</var> axis (column indexes) in rendered images.
         * This is usually 0.
         *
         * @return grid dimension mapped to image columns (usually 0).
         */
        public final int xDimension() {
            return xDimension;
        }

        /**
         * Returns dimension of the grid which is mapped to the <var>y</var> axis (row indexes) in rendered images.
         * This is usually 1.
         *
         * @return grid dimension mapped to image rows (usually 1).
         */
        public final int yDimension() {
            return yDimension;
        }

        /**
         * Returns the sample model of the rendered image to create.
         * The width and height of the returned sample model are the expected size of tiles in the rendered image,
         * as computed by {@link #getImageTileSize(int)} for dimensions returned by {@link #xDimension()} (width)
         * and {@link #yDimension()} (height).
         *
         * <p>The sample model has the number of bands specified in the {@code range} arguments of the constructor.
         * The {@linkplain DataBuffer data buffers} should store the sample values in order of increasing band index.
         * If the {@code range} argument specified bands in a different order, the reordering will be applied by the
         * returned {@code SampleModel}.</p>
         *
         * @return the sample model of the image to create.
         *
         * @see #getSampleModel(int[])
         */
        public final SampleModel getImageModel() {
            SampleModel model = modelForBandSubset;
            final int width  = getImageTileSize(xDimension);
            final int height = getImageTileSize(yDimension);
            if (model.getWidth() != width || model.getHeight() != height) {
                model = model.createCompatibleSampleModel(width, height);
            }
            return model;
        }

        /**
         * Whether the reading of tiles is deferred until {@link RenderedImage#getTile(int, int)} is invoked.
         * This is true if the user explicitly {@linkplain #setLoadingStrategy requested such deferred loading
         * strategy} and this method considers that it is worth to do so.
         *
         * @see #loadAtReadTime()
         */
        final boolean deferredTileReading() {
            if (loadingStrategy != RasterLoadingStrategy.AT_GET_TILE_TIME) {
                return false;
            }
            for (int i = virtualTileSize.length; --i >= 0;) {
                if (subsampling[i] >= virtualTileSize[i]) {
                    return false;
                }
            }
            return true;
        }

        /**
         * Returns the zero-based index of the pyramid level of this grid coverage resource.
         *
         * @see TileReadEvent#getPyramidLevel()
         */
        final int pyramidLevel() {
            return pyramidLevel;
        }

        /**
         * Creates a tiled grid coverage for the coverage subset described by this {@code Subset}.
         * If this subset uses the {@linkplain #getTileSize() tile size specified by the resource},
         * or use (for efficiency reasons) a {@linkplain #getVirtualTileSize(int) virtual tile size}
         * which is {@linkplain #supportsVirtualTileSize(long[]) supported by the resource},
         * then this method delegates to {@link #read(Subset)}.
         * Otherwise, this method returns a wrapper which will simulate the virtual tiling.
         *
         * <h4>Usage</h4>
         * This method is invoked by the default implementation of {@link #read(GridGeometry, int...)}.
         * This method should generally not be invoked by user's code. It is rather for overriding in subclasses.
         * The caller is responsible for holding the {@linkplain #getSynchronizationLock() synchronization lock}.
         *
         * @return the grid coverage for the specified domain, resolution and ranges.
         * @throws DataStoreException if the coverage cannot be created.
         * @throws RuntimeException if the coverage cannot be created for a reason not handled as a data store exception.
         *
         * @see #read(GridGeometry, int...)
         */
        protected GridCoverage createCoverage() throws DataStoreException {
            if (applyArtificialTiling) {
                return new GridCoverage2D(domain, ranges, new ArtificiallyTiledImage(this));
            }
            deferredCoverage = read(this);
            /*
             * The coverage returned by `read(subset)` implements the `AT_GET_TILE_TIME` loading strategy
             * and will simulate the `AT_RENDER_TIME` strategy if requested. Usually this coverage can be
             * returned directly. Only if the loading strategy is `AT_READ_TIME` (which is the default),
             * we force the immediate loading of all requested data.
             */
            if (loadAtReadTime) {
                Optional<GridCoverage2D> loaded = GridCoverage2D.castOrRender(deferredCoverage);
                if (loaded.isPresent()) {
                    return loaded.get();
                }
            }
            return deferredCoverage;
        }
    }

    /**
     * Prepares a description of the resource subset to be accepted by the {@link TiledGridCoverage} constructor.
     * This method is invoked by the default implementation of {@link #read(GridGeometry, int...)} for computing
     * the argument given to {@link #read(Subset)}. The default implementation is as below:
     *
     * {@snippet lang="java" :
     *     return new Subset(domain, range, ImageLayout.DEFAULT);
     *     }
     *
     * The {@link ImageLayout#DEFAULT} argument is a provider of virtual tile size suggestions.
     * See the {@linkplain Subset#Subset <code>Subset</code> constructor} for more information.
     * The suggested virtual tile sizes are submitted to the {@link #supportsVirtualTileSize(long[])}
     * method and, if accepted, used by the {@link TiledGridCoverage} constructor.
     *
     * <p>This method is invoked by the default implementation of {@link #read(GridGeometry, int...)}.
     * This method should generally not be invoked by user's code. It is rather for overriding in subclasses.
     * The caller is responsible for holding the {@linkplain #getSynchronizationLock() synchronization lock}.</p>
     *
     * @param  domain  the domain argument specified by user in a call to {@code GridCoverageResource.read(…)}.
     * @param  range   the range  argument specified by user in a call to {@code GridCoverageResource.read(…)}.
     * @return descriptions of the grid coverage subset identified by the given domain and range.
     * @throws DataStoreException if an error occurred while computing the subset description.
     * @throws RuntimeException in case of arithmetic error, Java2D error or other errors.
     *
     * @see Subset#Subset(GridGeometry, int[], ImageLayout)
     */
    protected Subset describeSubset(GridGeometry domain, int[] range) throws DataStoreException {
        return new Subset(domain, range, ImageLayout.DEFAULT);
    }

    /**
     * Extracts the component of the given {@code Dimension} which corresponds
     * to the given grid dimension index.
     *
     * @param  size       a size along the the <var>x</var> and <var>y</var> axes.
     * @param  dimension  index of the grid dimension for which the size is desired.
     * @return size along the given dimension.
     */
    private int sizeOf(final Dimension size, final int dimension) {
        if (dimension == xDimension) return size.width;
        if (dimension == yDimension) return size.height;
        return ImageLayout.DEFAULT_TILE_SIZE;
    }

    /**
     * Creates a coverage which will read the specified subset from this resource when first requested.
     * This method is invoked (indirectly) by the default implementation of {@link #read(GridGeometry, int...)}.
     * This method creates a subclass of {@link TiledGridCoverage} which will read tiles later, when first requested.
     * The implementation of this method does not need to care about synchronization, immediate (rather than deferred)
     * loading of tiles, logging of loading time and handling of {@link RuntimeException}.
     * Those tasks should be handled by the caller.
     *
     * @param  subset  desired grid extent, resolution and sample dimensions to read.
     * @return the grid coverage for the specified domain, resolution and ranges.
     * @throws DataStoreException if the coverage cannot be created.
     * @throws RuntimeException if the coverage cannot be created for a reason not handled as a data store exception.
     *
     * @see Subset#createCoverage()
     * @see TiledGridCoverage#TiledGridCoverage(Subset)
     */
    protected abstract TiledGridCoverage read(Subset subset) throws DataStoreException;

    /**
     * Loads a subset of the grid coverage represented by this resource.
     * While this method name suggests an immediate reading, the actual reading may be deferred.
     * This method performs the following steps:
     *
     * <ol>
     *   <li>Selects a {@code TiledGridCoverageResource} instance for the pyramid level
     *       which is considered the best fit for the resolution of the specified {@code domain}.
     *       The selected instance may be {@code this}.</li>
     *   <li>Invokes the {@link #describeSubset(GridGeometry, int[])} method on the instance selected in above step.
     *       The created {@link Subset} contains tiling and subsampling information adapted to the pyramid level.</li>
     *   <li>Invokes the {@link Subset#createCoverage()} method on the {@code Subset} created in above step.</li>
     *   <li>Above {@code createCoverage()} method <em>may</em> callback {@link #read(Subset)} immediately,
     *       or may defer that callback to a later time. That callback is done on the same
     *       {@code TiledGridCoverageResource} instance as the one that created the {@code Subset}
     *       (i.e., the instance selected in the first step as the best fit for the pyramid level).</li>
     *   <li>If the {@linkplain #getLoadingStrategy() current loading strategy} is
     *       {@link RasterLoadingStrategy#AT_READ_TIME}, forces the immediate reading of tiles
     *       and logs the time required for this operation.</li>
     * </ol>
     *
     * These steps are executed inside a block synchronized on the
     * {@linkplain #getSynchronizationLock() synchronization lock}.
     *
     * @param  domain  desired grid extent and resolution, or {@code null} for reading the whole domain.
     * @param  ranges  0-based indices of sample dimensions to read, or {@code null} or an empty sequence for reading them all.
     * @return the grid coverage for the specified domain and ranges.
     * @throws DataStoreException if an error occurred while reading the grid coverage data.
     *
     * @see #describeSubset(GridGeometry, int[])
     * @see Subset#createCoverage()
     */
    @Override
    public GridCoverage read(final Domain domain, final int... ranges) throws DataStoreException {
        TiledGridCoverageResource bestFit;
        final GridGeometry subAOI;  // Subsampled area of interest.
        if (domain == null || domain instanceof GridGeometry) {
            subAOI = (GridGeometry) domain;
        } else {
            subAOI = getDomain().derive().subgrid(domain).build();
        }
        synchronized (getSynchronizationLock()) {
            /*
             * Select the pyramid which fits bet the request (taking in account, for example, the CRS),
             * then select the highest pyramid level (overview) with a resolution equal or better than
             * the requested resolution.
             */
            final Pyramid pyramid = choosePyramid(subAOI, ranges);
            if (pyramid == null || (bestFit = pyramid.representative()) == null) {
                return readAtThisPyramidLevel(subAOI, ranges, null);
            }
            int level = 0;
            final double[] request = bestFit.convertResolutionOf(subAOI);
            bestFit = null;
            if (request == null) {
                final OptionalInt numberOfLevels = pyramid.numberOfLevels();
                if (numberOfLevels.isPresent()) {
                    level   = numberOfLevels.getAsInt() - 1;
                    bestFit = pyramid.forPyramidLevel(level);
                }
            }
            if (bestFit == null) {
                level = -1;
                TiledGridCoverageResource c;
                while ((c = pyramid.forPyramidLevel(level + 1)) != null) {
                    bestFit = c;
                    level++;
                    if (request != null) {
                        final double[] resolution = c.getDomainWithDefaults().getResolution(true);
                        if (!(request[xDimension] < resolution[xDimension] ||  // Use `!` for catching NaN.
                              request[yDimension] < resolution[yDimension])) break;
                    }
                }
            }
            if (bestFit == null || bestFit == this) {
                return readAtThisPyramidLevel(subAOI, ranges, null);
            }
            bestFit.pyramidLevel = level;
            bestFit.xDimension = xDimension;
            bestFit.yDimension = yDimension;
            bestFit.loadingStrategy = loadingStrategy;
        }
        // Invoke outside the synchronization lock because the new lock may be different.
        return bestFit.readAtThisPyramidLevel(subAOI, ranges, listeners);
    }

    /**
     * Implementation of {@link #read(GridGeometry, int...)} on the selected pyramid level.
     * This method may be invoked on the same instance as {@code read(…)} or a different instance.
     *
     * @param  domain  desired grid extent and resolution, or {@code null} for reading the whole domain.
     * @param  ranges  0-based indices of sample dimensions to read, or {@code null} or an empty sequence for reading them all.
     * @param  listenersOfLevel0  listeners of the resource at level 0, can be {@code null} if that resource is {@code this}.
     * @return the grid coverage for the specified domain and ranges.
     * @throws DataStoreException if an error occurred while reading the grid coverage data.
     *
     * @see #readAtGetTileTime(GridGeometry, int[])
     */
    private GridCoverage readAtThisPyramidLevel(final GridGeometry domain, final int[] ranges, final StoreListeners listenersOfLevel0)
            throws DataStoreException
    {
        final GridCoverage coverage;
        final TiledGridCoverage deferredCoverage;
        final long startTime = System.nanoTime();
        synchronized (getSynchronizationLock()) {
            try {
                final var subset = describeSubset(domain, ranges);
                if (listenersOfLevel0 != null) {
                    subset.listenersOfLevel0 = listenersOfLevel0;
                }
                coverage = subset.createCoverage();
                deferredCoverage = subset.deferredCoverage;
            } catch (RuntimeException e) {
                /*
                 * The `coverage.render(…)` implementation may have wrapped the checked `DataStoreException`
                 * because of API restriction. In that case we can unwrap the exception here since this API
                 * allows it. This is one of the reasons for preferring the `AT_READ_TIME` loading mode.
                 */
                Throwable cause = e.getCause();
                if (cause instanceof DataStoreException) {
                    throw (DataStoreException) cause;
                }
                /*
                 * The `CannotEvaluateException` wrapper is created by `TiledGridCoverage.render(…)`,
                 * in which case we avoid that level of indirection for making stack trace simpler.
                 * But if the exception is another kind, keep it.
                 */
                if (cause == null || !(e instanceof CannotEvaluateException)) {
                    cause = e;
                }
                throw canNotRead(listeners.getSourceName(), domain, cause);
            }
        }
        /*
         * Log outside the synchronization block because we have no reason to block other threads here.
         * Log only if the reading has not been deferred, otherwise the reported time is not meaningful.
         */
        if (deferredCoverage != null && deferredCoverage != coverage) {
            logReadOperation(deferredCoverage.getContentPath(null), deferredCoverage.getDomain(), startTime);
        }
        return coverage;
    }

    /**
     * Returns a coverage which will read the tiles as late as possible.
     * The tiling uses the {@linkplain #getTileSize() real tile size} (no virtual tiles).
     *
     * @param  domain  desired grid extent and resolution, or {@code null} for reading the whole domain.
     * @param  ranges  0-based indices of sample dimensions to read, or {@code null} or an empty sequence for reading them all.
     * @return the coverage.
     * @throws DataStoreException if an error occurred while reading the grid coverage data.
     *
     * @see #readAtThisPyramidLevel(GridGeometry, int[], StoreListeners)
     */
    final TiledGridCoverage readAtGetTileTime(final GridGeometry domain, final int[] range) throws DataStoreException {
        synchronized (getSynchronizationLock()) {
            final RasterLoadingStrategy old = loadingStrategy;
            try {
                loadingStrategy = RasterLoadingStrategy.AT_GET_TILE_TIME;
                return read(new Subset(domain, range, null));
            } catch (RuntimeException e) {
                throw canNotRead(listeners.getSourceName(), null, e);
            } finally {
                loadingStrategy = old;
            }
        }
    }

    /**
     * Chooses the pyramid to use for reading the specified subset from this resource.
     * This method should return an element of the list returned by {@link #getPyramids()}.
     * The chosen pyramid should be a best match, but does not need to be an exact match.
     *
     * <p>The current implementation returns the first pyramid returned by {@link #getPyramids()}.
     * Future versions of Apache <abbr>SIS</abbr> may improve this algorithm for taking in account
     * at least the <abbr>CRS</abbr>.</p>
     *
     * @param  domain  desired grid extent and resolution, or {@code null} for reading the whole domain.
     * @param  ranges  0-based indices of sample dimensions to read, or {@code null} or an empty sequence for reading them all.
     * @return the pyramid to use, or {@code null} if no pyramid can satisfy the given request.
     * @throws DataStoreException if an error occurred while reading the grid coverage data.
     */
    protected Pyramid choosePyramid(final GridGeometry domain, final int[] ranges) throws DataStoreException {
        return Containers.peekFirst(getPyramids());     // See javadoc about possible change in future SIS version.
    }

    /**
     * Whether this resource supports immediate loading of raster data.
     * Current implementation does not support immediate loading if the data cube has more than 2 dimensions.
     * Non-immediate loading allows users to specify two-dimensional slices.
     */
    private boolean supportImmediateLoading() throws DataStoreException {
        return getTileSize().length == BIDIMENSIONAL;
    }

    /**
     * Returns an indication about when the "physical" loading of raster data will happen.
     *
     * @return current raster data loading strategy for this resource.
     * @throws DataStoreException if an error occurred while fetching data store configuration.
     */
    @Override
    public RasterLoadingStrategy getLoadingStrategy() throws DataStoreException {
        synchronized (getSynchronizationLock()) {
            if (loadingStrategy == null) {
                setLoadingStrategy(supportImmediateLoading());
            }
            return loadingStrategy;
        }
    }

    /**
     * Sets the preferred strategy about when to do the "physical" loading of raster data.
     *
     * @param  strategy  the desired strategy for loading raster data.
     * @return {@code true} if the given strategy has been accepted, or {@code false}
     *         if this implementation replaced the given strategy by an alternative.
     * @throws DataStoreException if an error occurred while setting data store configuration.
     */
    @Override
    public boolean setLoadingStrategy(final RasterLoadingStrategy strategy) throws DataStoreException {
        synchronized (getSynchronizationLock()) {
            if (strategy == RasterLoadingStrategy.AT_GET_TILE_TIME) {
                loadingStrategy = strategy;
            } else if (strategy != null) {
                setLoadingStrategy(strategy == RasterLoadingStrategy.AT_READ_TIME && supportImmediateLoading());
            }
            return super.setLoadingStrategy(strategy);
        }
    }

    /**
     * Sets the strategy for the given flag.
     *
     * @param  loadAtReadTime  whether all tiles should be read immediately
     *         at {@code read(…)} method call or deferred at a later time.
     */
    private void setLoadingStrategy(final boolean loadAtReadTime) {
        loadingStrategy = loadAtReadTime ? RasterLoadingStrategy.AT_READ_TIME
                                         : RasterLoadingStrategy.AT_RENDER_TIME;
    }

    /**
     * Sets the mapping from grid dimensions to image axes.
     * This method specifies the dimensions of the slices obtained
     * when {@linkplain TiledGridCoverage#readTiles reading tiles}.
     * The values specified to this method are used, directly or indirectly, at {@link Subset} creation time.
     * Therefore, calls to this method have an effect on the next {@link TiledGridCoverage} instances to be read,
     * but not on the instances that are already read.
     *
     * <p>If this method is never invoked, then by default
     * the dimension 0 of the grid is mapped to the image <var>x</var> axis and
     * the dimension 1 of the grid is mapped to the image <var>y</var> axis.</p>
     *
     * @param  xDimension  dimension of the grid which is mapped to the <var>x</var> axis (column indexes) in rendered images.
     * @param  yDimension  dimension of the grid which is mapped to the <var>y</var> axis (row indexes) in rendered images.
     * @throws IllegalArgumentException if {@code xDimension} or {@code yDimension} is negative, or the two values are equal.
     * @throws DataStoreException if another error occurred while setting the mapping from grid dimensions to image axes.
     *
     * @see TiledGridCoverage#xDimension
     * @see TiledGridCoverage#yDimension
     * @see GridExtent#getSubspaceDimensions(int)
     */
    protected void setRasterSubspaceDimensions(final int xDimension, final int yDimension) throws DataStoreException {
        final int max = getDomain().getDimension() - 1;
        ArgumentChecks.ensureBetween("xDimension", 0, max, xDimension);
        ArgumentChecks.ensureBetween("yDimension", 0, max, yDimension);
        if (xDimension == yDimension) {
            throw new IllegalArgumentException(errors().getString(Errors.Keys.IllegalArgumentValue_2, "yDimension", "xDimension"));
        }
        this.xDimension = xDimension;
        this.yDimension = yDimension;
    }

    /**
     * Returns information about the {@code TileMatrixSet} instances to create.
     * If the returned list is non-empty, then the first element <em>shall</em> be the default pyramid
     * using the same Coordinate Reference System (<abbr>CRS</abbr>) as this Grid Coverage Resource.
     * Other elements, if any, can use any <abbr>CRS</abbr>.
     *
     * <p>This method is invoked by the default implementation of {@link #getTileMatrixSets()} when first needed.
     * By default, this method returns an empty list if this resource is untiled, or otherwise a list of exactly
     * one element describing a pyramid of only one level.
     * This single level describes a {@link TileMatrix} at the resolution of this {@code TiledGridCoverageResource}.</p>
     *
     * @return information about the tile matrix sets to create.
     * @throws DataStoreException if an error occurred while fetching information about the pyramid.
     *
     * @see #getAvailableResolutions()
     * @see #getTileMatrixSets()
     */
    protected List<Pyramid> getPyramids() throws DataStoreException {
        final GridGeometry gridGeometry = getDomainWithDefaults();
        if (gridGeometry.isDefined(GridGeometry.EXTENT | GridGeometry.RESOLUTION)) {
            if (isTiled(gridGeometry.getExtent())) {
                return List.of(new Pyramid() {
                    @Override public OptionalInt numberOfLevels() {return OptionalInt.of(1);}
                    @Override public TiledGridCoverageResource forPyramidLevel(int level) {
                        return (level == 0) ? TiledGridCoverageResource.this : null;
                    }
                });
            }
        }
        return List.of();
    }

    /**
     * Returns the grid geometry with missing properties defaulting to the properties of a grid <abbr>CRS</abbr>.
     * This method usually returns {@link #getDomain()} unchanged, except in the following rare circumstance:
     * if the grid geometry has no resolution, no "grid to <abbr>CRS</abbr>" transform and no <abbr>CRS</abbr>,
     * then this method returns a grid geometry with the resolution set to 1,
     * <i>i.e.</i> the resolution is defined as one unit of grid cell.
     *
     * <p>This method can be invoked for computing the grid geometry of {@link TiledGridCoverage}.
     * This is particularly important in the context of pyramids because the levels are selected
     * on the basis of their resolution. Implementations of {@link Pyramid#forPyramidLevel(int)}
     * are encouraged to use this method for the base level, and only that level.</p>
     *
     * @return grid geometry potentially completed with the addition of resolution and engineering <abbr>CRS</abbr>.
     * @throws DataStoreException if an error occurred while reading definitions from the underlying data store.
     *
     * @since SIS 1.8
     */
    protected GridGeometry getDomainWithDefaults() throws DataStoreException {
        synchronized (getSynchronizationLock()) {
            GridGeometry gridGeometry = gridGeometryWithDefaults;
            if (gridGeometry == null) {
                gridGeometry = getDomain();
                if (!gridGeometry.isDefined(GridGeometry.GRID_TO_CRS)) {
                    gridGeometry = gridGeometry.defaultToGridCRS(StoreUtilities.gridCrsName(this, gridGeometry));
                }
                gridGeometryWithDefaults = gridGeometry;
            }
            return gridGeometry;
        }
    }

    /**
     * @deprecated Renamed {@link #getDomainWithDefaults()} for consistency.
     *
     * @return grid geometry potentially completed with the addition of resolution and engineering <abbr>CRS</abbr>.
     * @throws DataStoreException if an error occurred while reading definitions from the underlying data store.
     */
    @Deprecated(since="1.8")
    protected final GridGeometry getGridGeometryWithDefaults() throws DataStoreException {
        return getDomainWithDefaults();
    }

    /**
     * Description of a {@code TileMatrixSet} implemented as an image pyramid.
     * This interface is used by the default implementation of {@link #getTileMatrixSets()}.
     * There is usually only one pyramid per {@link TiledGridCoverageResource} instance,
     * but many pyramids may exist, for example, if data are offered in different
     * Coordinate Reference System (<abbr>CRS</abbr>).
     *
     * <p>Each pyramid can have an arbitrary number of levels.
     * It is recommended to have one pyramid level for each {@link #getAvailableResolutions() preferred resolutions}.
     * The pyramid levels must be sorted from coarsest resolution (at level 0) to finest resolution.</p>
     *
     * <p>The number of levels is unspecified because some data stores cannot provide this information in advance.
     * Instead, the {@link #forPyramidLevel(int)} method will be invoked with different argument values when each
     * level is first requested, until that method returns {@code null} for a level too high.</p>
     *
     * @author  Martin Desruisseaux (Geomatys)
     * @version 1.7
     * @since SIS 1.7
     */
    public static interface Pyramid {
        /**
         * Returns an identifier for this pyramid. The default implementation returns <abbr>TMS</abbr>
         * as the abbreviation of "Tile Matrix Set". This is often sufficient in the common case where
         * there is only one Tile Matrix Set per Grid Coverage Resource.
         *
         * <p>This value is used for building the value of {@link TileMatrixSet#getIdentifier()}.</p>
         *
         * @return an identifier for this pyramid. Default is {@code "TMS"}.
         *
         * @see TileMatrixSet#getIdentifier()
         */
        default String identifier() {
            return "TMS";
        }

        /**
         * Returns an identifier for the given level of this pyramid. The returned identifier
         * will be local in the namespace of the pyramid {@linkplain #identifier() identifier}.
         *
         * @param  level  the pyramid level where 0 is the level with the coarsest resolution.
         * @return a local identifier for the specified level.
         */
        default String identifierOfLevel(int level) {
            return "L" + level;
        }

        /**
         * Returns the level in this pyramid for the given local identifier.
         * This method is the converse of {@link #identifierOfLevel(int)}.
         *
         * @param  identifier  the identifier for which to get the pyramid level.
         * @return pyramid level associated with the given identifier.
         * @throws IllegalArgumentException if the given identifier is not recognized by this pyramid.
         */
        default int levelOfIdentifier(final String identifier) {
            if (identifier.isEmpty() || identifier.charAt(0) != 'L') {
                throw new IllegalArgumentException(identifier);
            }
            // Note: `NumberFormatException` is a subtype of `IllegalArgumentException`.
            return Integer.parseInt(identifier.substring(1));
        }

        /**
         * Returns the number of pyramid levels if this information is known.
         * The returned value is empty if computing the number of levels is costly.
         * For iterations over pyramid levels, it is generally preferable to invoke
         * {@link #forPyramidLevel(int)} with increasing {@code level} values until
         * that method returns {@code null}.
         *
         * @return the number of pyramid levels if this information is known.
         */
        default OptionalInt numberOfLevels() {
            return OptionalInt.empty();
        }

        /**
         * Returns a resource which is representative of all pyramid levels except for the resolution.
         * The default implementation returns the resource at level 0, <i>i.e.</i> the overview.
         * Some formats such as <abbr>TIFF</abbr> rather use the image at the finest resolution
         * as the base image from which other images are derived.
         *
         * <p>This method is invoked for fetching metadata such as the Coordinate Reference System.
         * It is usually not invoked for reading pixel values, as the resolution can be anything.</p>
         *
         * @return a resource representative of all levels (ignoring resolution), or {@code null} if none.
         * @throws DataStoreException if an error occurred while creating the resource.
         */
        default TiledGridCoverageResource representative() throws DataStoreException {
            return forPyramidLevel(0);
        }

        /**
         * Returns a resource for the same data as this resource but at a different resolution level.
         * The resource at index 0 shall be the resource with the coarsest resolution (the overview),
         * and resources at increasing index values shall be resources with increasingly finer resolutions.
         * If the specified level is equal or greater than the number of levels in this pyramid,
         * then this method shall return {@code null}.
         *
         * <p>If this method returns a non-null instance <var>r</var>, then the following condition should hold:
         * {@code r.getDomain().getResolution(false)} should be equal, ignoring NaN values and rounding errors,
         * to {@code getAvailableResolutions().get(level)}.</p>
         *
         * @param  level  the pyramid level where 0 is the level with the coarsest resolution (the overview).
         * @return a resource for data at the specified pyramid level, or {@code null} if the given level is too high.
         * @throws DataStoreException if an error occurred while creating the resource.
         *
         * @see #getAvailableResolutions()
         * @see #getDomainWithDefaults()
         */
        TiledGridCoverageResource forPyramidLevel(int level) throws DataStoreException;

        /**
         * Returns the name factory to use for creating identifiers of tiles and tile matrices.
         * The default implementation returns {@link DefaultNameFactory#provider()}.
         * Subclasses can override for more control on the identifiers to create.
         *
         * @return the name factory to use for creating identifiers of tiles and tile matrices.
         */
        default NameFactory nameFactory() {
            return DefaultNameFactory.provider();
        }
    }

    /**
     * Returns the localized resources for error messages.
     */
    final Errors errors() {
        return Errors.forLocale(listeners.getLocale());
    }

    /**
     * Clears all data cached in this resource, forcing the data to be reloaded when needed again.
     */
    @Override
    protected void clearCache() {
        synchronized (getSynchronizationLock()) {
            rasters.clear();
            super.clearCache();
        }
    }
}
