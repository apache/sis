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

import java.util.Map;
import java.util.LinkedHashMap;
import java.util.BitSet;
import java.util.Vector;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.Objects;
import java.util.ConcurrentModificationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Callable;
import java.util.concurrent.Future;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.image.ColorModel;
import java.awt.image.SampleModel;
import java.awt.image.Raster;
import java.awt.image.WritableRaster;
import java.awt.image.RasterFormatException;
import java.awt.image.RenderedImage;
import java.awt.image.ImagingOpException;
import org.opengis.referencing.operation.MathTransform;
import org.opengis.referencing.operation.MathTransform2D;
import org.opengis.referencing.operation.TransformException;
import org.apache.sis.geometry.Shapes2D;
import org.apache.sis.referencing.operation.transform.MathTransforms;
import org.apache.sis.image.internal.shared.WritableTiledImage;
import org.apache.sis.image.internal.shared.TilePlaceholder;
import org.apache.sis.image.internal.shared.ImageUtilities;
import org.apache.sis.image.internal.shared.FillValues;
import org.apache.sis.image.curve.RadialFromCorner;
import org.apache.sis.image.curve.SpaceFilling;
import org.apache.sis.coverage.grid.PixelInCell;
import org.apache.sis.pending.jdk.JDK18;
import org.apache.sis.system.CommonExecutor;
import org.apache.sis.util.ArraysExt;
import org.apache.sis.util.Disposable;
import org.apache.sis.util.Exceptions;
import org.apache.sis.util.ArgumentChecks;
import org.apache.sis.util.logging.Logging;
import org.apache.sis.util.resources.Errors;

// Specific to the geoapi-3.1 and geoapi-4.0 branches:
import org.opengis.coverage.grid.SequenceType;


/**
 * An image which is the result of aggregating the pixel values of other images.
 * Aggregating is the action of computing the pixel values of this image from the
 * values of overlapping pixels in source images.
 * The aggregation can be performed by statistic methods such as weighted average.
 * Each source image is associated with a {@link MathTransform} which converts pixel corner
 * coordinates from the <em>source</em> image to pixel corner coordinates in <em>this</em> image.
 *
 * <p>This image class can be used as an alternative to {@link ResampledImage}
 * when an aggregation method is desired instead of an interpolation method.
 * For example, weighted averages are preferred to bilinear interpolations when
 * pixel values are proportional to physical energy and the total energy needs to be preserved.
 * {@code AggregatedImage} can also be used as a fallback
 * when {@code ResampledImage} fails because of a {@link TransformException}.
 * Since {@code ResampledImage} and {@code AggregatedImage} use {@link MathTransform} in opposite directions,
 * an exception thrown in one direction may be absent in the opposite direction.</p>
 *
 * <h2>Memory consumption of aggregated images</h2>
 * Contrary to {@link ComputedImage}, by default this image computes all tiles immediately as soon as one tile
 * is requested. For very large images, {@link ResampledImage} is preferred because it defers computation on a
 * tile-by-tile basis instead of computing the whole image early. If nevertheless {@code AggregatedImage} is
 * used with large image, it is strongly recommended to invoke {@link #areaOfInterest(Rectangle)} with the
 * pixel coordinates of a sub-region which will be read, in order to reduce the number of tiles to compute.
 *
 * @author  Martin Desruisseaux (Geomatys)
 * @version 1.8
 *
 * @since SIS 1.8
 */
public class AggregatedImage extends MonolithicImage implements Disposable {
    /**
     * An image to aggregate together with its transforms from <em>source</em> to <em>aggregated</em> image.
     *
     * @author  Martin Desruisseaux (Geomatys)
     * @version 1.8
     *
     * @since SIS 1.8
     */
    public static class Source {
        /**
         * A source image providing values for the aggregated image to create.
         */
        public final RenderedImage source;

        /**
         * Transform of pixel coordinates from <em>source</em> image to <em>aggregated</em> image.
         * The transform shall map {@linkplain PixelInCell#CELL_CORNER pixel corners}.
         */
        public final MathTransform fromSource;

        /**
         * The two-dimensional variant of {@link #fromSource}.
         * This two-dimensional restriction may be relaxed in a future version.
         * The target image could be an array of target images forming a three-dimensional cube.
         */
        final MathTransform2D fromSource2D;

        /**
         * Creates a new (source, transform) pair.
         *
         * @param source     a source image providing values for the aggregated image to create.
         * @param fromSource transform of pixel coordinates from <em>source</em> image to <em>aggregated</em> image.
         */
        public Source(final RenderedImage source, final MathTransform fromSource) {
            this.source     = Objects.requireNonNull(source);
            this.fromSource = Objects.requireNonNull(fromSource);
            fromSource2D    = MathTransforms.bidimensional(fromSource);
        }

        /*
         * A future version may add a global weight for the whole image. It may be useful
         * for aggregating images at different times or heights, with some times or heights
         * closer than others to the targeted time or height.
         */
    }

    /**
     * Images containing the pixels to aggregate in this image, together with their conversions
     * of pixel coordinates from <em>source</em> images to <em>this</em> image.
     *
     * The array is also used as a lock for things related to change detection in sources.
     */
    private final Source[] sources;

    /**
     * Domain of pixel coordinates in this image.
     */
    private final int minX, minY, width, height;

    /**
     * Index of the first tile. This is usually 0.
     */
    private final int minTileX, minTileY;

    /**
     * Number of tiles along the <var>x</var> and <var>y</var> directions.
     * Stored in order to guarantee that those values are stable.
     */
    private final int numXTiles, numYTiles;

    /**
     * The sample model declared at construction time.
     */
    protected final SampleModel sampleModel;

    /**
     * The fill values in a helper class for filling new tiles to that value.
     */
    private final FillValues filler;

    /**
     * Provider of empty tiles. Used when no source intersect a tile of this aggregated image.
     */
    private final TilePlaceholder emptyTiles;

    /**
     * Number of bands in which some values will be aggregated.
     * This is usually the number of bands given by {@link SampleModel#getNumBands()},
     * but may be smaller if all source images have a smaller number of bands.
     */
    private final int effectiveNumBands;

    /**
     * Number of values per sample needed by the accumulator during the computation phase.
     * For example we need two values for computing averages: the sum and the number of values in the sum.
     */
    private static final int NUM_ACCUMULATORS = 2;

    /**
     * Width and height of each chunk, in number of cells. Each cell contains many bands.
     * The size of accumulator chunks does not need to be related to the size of image tiles.
     * We prefer a relatively small chunk size in order to create small temporary arrays
     * during {@link SourceScanner} execution.
     */
    private static final int CHUNK_SIZE = 32;

    /**
     * All tiles in a row-major fashion. The array elements are initially {@code null}.
     * Some tiles will be created together the first time that a tile is requested.
     * For each tile at index <var>i</var>, the {@code computedTiles.get(i)} bit tells
     * whether that tile has been computed. If a tile is marked as computed while the
     * corresponding array element is still null, it means that the tile is empty.
     *
     * @see #getTile(int, int)
     */
    private final WritableRaster[] tiles;

    /**
     * For each element of the {@link #tiles} array,
     * whether the corresponding tile (at the same index) has been computed.
     *
     * <p><b>Lock:</b> accesses to this field are synchronized on {@code this}.</p>
     */
    private final BitSet computedTiles;

    /**
     * Tiles which will be computed together the next time that a tile will be requested.
     * A null value means that no tile region have been explicitly requested.
     *
     * <p><b>Lock:</b> accesses to this field are synchronized on {@link #tiles}.</p>
     *
     * @see #requestedTiles()
     * @see #prefetch(Rectangle)
     */
    private BitSet requestedTiles;

    /**
     * Indexes of updated tiles for each source, or {@code null} if there are no change in the sources.
     * If the array is non-null, some elements may still be {@code null} if the source didn't changed.
     * Indexes are the same as {@link #sources}, i.e. {@code updatedSourceTiles[i]} lists which tiles
     * of {@code sources[i].source} need to be scanned again for updating this aggregated image.
     *
     * <p><b>Lock:</b> accesses to this field are synchronized on {@link #sources}.</p>
     *
     * @see #sourceTileChanged(RenderedImage, int, int)
     */
    private BitSet[] updatedSourceTiles;

    /**
     * Whether parallel execution is allowed.
     * If {@code true}, may threads can be used for aggregating the pixel values.
     */
    protected boolean parallel;

    /**
     * Creates a new image which will aggregate the given images. The operation requires transforms
     * (which can be non-linear) from the specified <em>source</em> images to <em>this</em> image.
     * The transforms shall map {@linkplain PixelInCell#CELL_CORNER pixel corners}.
     *
     * @param  sources      the images to aggregate with their transforms from <em>source</em> to <em>this</em>.
     * @param  layout       preferences about how to derive a sample model for this aggregated image.
     * @param  bounds       domain of pixel coordinates of this aggregated image, or {@code null} for automatic.
     * @param  aggregation  the method to use for performing aggregations.
     * @param  fillValues   the values to use for sample values not covered by a source.
     * @throws TransformException if {@code bounds} is null and an error occurred while computing automatic bounds.
     */
    public AggregatedImage(Source[] sources,
                     final ImageLayout layout,
                           Rectangle bounds,
                     final Aggregation aggregation,
                     final Number[] fillValues)
            throws TransformException
    {
        ArgumentChecks.ensureNonEmpty("sources",     sources);
        ArgumentChecks.ensureNonNull ("layout",      layout);
        ArgumentChecks.ensureNonNull ("aggregation", aggregation);   // Anticipation for a future version.
        this.sources = sources = sources.clone();
        RenderedImage template = null;
        /*
         * Store sources and transforms, checking their validity in same time.
         * Also compute the image bounds if it was not explicitly specified.
         */
        final boolean computeBounds = (bounds == null);
        for (int i=0; i<sources.length; i++) {
            final Source entry = sources[i];
            ArgumentChecks.ensureNonNullElement("sources", i, entry);
            final int n = ImageUtilities.getNumBands(entry.source);
            if (n > ImageUtilities.getNumBands(template)) {
                template = entry.source;
            }
            if (computeBounds) {
                final Rectangle boundsOfSource = ImageUtilities.getBounds(entry.source);
                Shapes2D.transform(entry.fromSource2D, boundsOfSource, boundsOfSource);
                if (bounds == null) {
                    bounds = boundsOfSource;
                } else {
                    bounds.add(boundsOfSource);
                }
            }
        }
        /*
         * Store the specified or inferred image bounds.
         * Use the bounds for inferring a sample model.
         */
        ArgumentChecks.ensureStrictlyPositive("width",  width  = bounds.width);
        ArgumentChecks.ensureStrictlyPositive("height", height = bounds.height);
        minX              = bounds.x;
        minY              = bounds.y;
        minTileX          = layout.preferredMinTileX;
        minTileY          = layout.preferredMinTileY;
        sampleModel       = layout.createCompatibleSampleModel(template, bounds);
        numXTiles         = JDK18.ceilDiv(width,  sampleModel.getWidth());
        numYTiles         = JDK18.ceilDiv(height, sampleModel.getHeight());
        tiles             = new WritableRaster[Math.multiplyExact(numXTiles, numYTiles)];
        computedTiles     = new BitSet(tiles.length);
        effectiveNumBands = Math.min(sampleModel.getNumBands(), ImageUtilities.getNumBands(template));
        if (effectiveNumBands >= Integer.MAX_VALUE / (CHUNK_SIZE * CHUNK_SIZE * NUM_ACCUMULATORS)) {
            throw new RasterFormatException(Errors.format(Errors.Keys.IllegalPropertyValue_2, "numBands", effectiveNumBands));
        }
        filler = new FillValues(sampleModel, fillValues, true);
        emptyTiles = TilePlaceholder.filled(sampleModel, filler);
    }

    /**
     * Returns all source images.
     */
    @Override
    final RenderedImage[] getSourceImages() {
        final var images = new RenderedImage[sources.length];
        Arrays.setAll(images, (i) -> sources[i].source);
        return images;
    }

    /**
     * Returns the immediate sources of image data for this image.
     * This method returns all sources specified at construction time.
     *
     * @return the immediate sources.
     */
    @Override
    @SuppressWarnings("UseOfObsoleteCollectionType")
    public Vector<RenderedImage> getSources() {
        return new Vector<>(Arrays.asList(getSourceImages()));
    }

    /**
     * Returns the color model of this aggregated image.
     * The default implementation returns the color model of the first compatible source.
     *
     * @return the color model, or {@code null} if unspecified.
     */
    @Override
    public ColorModel getColorModel() {
        for (final Source entry : sources) {
            final ColorModel cm = entry.source.getColorModel();
            if (cm != null && cm.isCompatibleSampleModel(getSampleModel())) {
                return cm;
            }
        }
        return null;
    }

    /**
     * Returns the sample model associated with this image.
     * All rasters returned from this image will have this sample model.
     *
     * @return the sample model of this image.
     */
    @Override
    public SampleModel getSampleModel() {
        return sampleModel;
    }

    /**
     * Returns the number of columns in this image.
     * This is the {@link Rectangle#width} value of the {@code bounds} specified or inferred at construction time.
     *
     * @return number of columns in this image.
     */
    @Override
    public int getWidth() {
        return width;
    }

    /**
     * Returns the number of rows in this image.
     * This is the {@link Rectangle#height} value of the {@code bounds} specified or inferred at construction time.
     *
     * @return number of rows in this image.
     */
    @Override
    public int getHeight() {
        return height;
    }

    /**
     * Returns the minimum <var>x</var> coordinate (inclusive) of this image.
     * This is the {@link Rectangle#x} value of the {@code bounds} specified
     * or inferred at construction time.
     */
    @Override
    public int getMinX() {
        return minX;
    }

    /**
     * Returns the minimum <var>y</var> coordinate (inclusive) of this image.
     * This is the {@link Rectangle#y} value of the {@code bounds} specified
     * or inferred at construction time.
     */
    @Override
    public int getMinY() {
        return minY;
    }

    /**
     * Returns the minimum tile index in the <var>x</var> direction. This is often 0.
     */
    @Override
    public int getMinTileX() {
        return minTileX;
    }

    /**
     * Returns the minimum tile index in the <var>y</var> direction. This is often 0.
     */
    @Override
    public int getMinTileY() {
        return minTileY;
    }

    /**
     * Returns the number of tiles in the <var>x</var> direction.
     */
    @Override
    public int getNumXTiles() {
        return numXTiles;
    }

    /**
     * Returns the number of tiles in the <var>y</var> direction.
     */
    @Override
    public int getNumYTiles() {
        return numYTiles;
    }

    /**
     * Returns the bounding box of the given tiles, in pixel units relative to the image upper-left corner.
     * The result is clipped to the image bounds, because tiles in the last row or column may extend beyond.
     * The clip is done in such a way that {@code x + width} and {@code y + height} do not overflow.
     * The given {@code dirtyTiles} set shall be non-empty.
     *
     * @param  dirtyTiles  non-empty row-major indexes of the tiles for which to compute the bounding box.
     * @return bounding box of the given tiles, in pixel units relative to ({@link #minX}, {@link #minY}).
     */
    private Rectangle pixelBounds(final BitSet dirtyTiles) {
        int start = dirtyTiles.nextSetBit(0);
        int ymin  = start / numXTiles;
        int ymax  = (dirtyTiles.length() - 1) / numXTiles + 1;
        int xmin  = Integer.MAX_VALUE;   // Inclusive.
        int xmax  = Integer.MIN_VALUE;   // Exclusive.
        do {
            int end = dirtyTiles.nextClearBit(start);     // Exclusive end of a sequence of consecutive tiles.
            if ((end-1)/numXTiles != start/numXTiles) {   // Check if the sequence spans two rows or more.
                xmax = numXTiles;
                xmin = 0;
                break;
            }
            final int x = start % numXTiles;
            xmin  = Math.min(xmin, x);
            xmax  = Math.max(xmax, x + (end - start));
            start = dirtyTiles.nextSetBit(end);
        } while (start >= 0);
        final int tileWidth  = sampleModel.getWidth();
        final int tileHeight = sampleModel.getHeight();
        final int x = Math.multiplyExact(xmin, tileWidth);
        final int y = Math.multiplyExact(ymin, tileHeight);
        return new Rectangle(x, y,
                (int) Math.min(((xmax - (long) xmin) * tileWidth),  width  - x),
                (int) Math.min(((ymax - (long) ymin) * tileHeight), height - y));
    }

    /**
     * Returns a tile of this image, computing it when needed.
     *
     * @param  tileX  the column index of the tile to get.
     * @param  tileY  the row index of the tile to get.
     * @return the tile at the given index (never null).
     * @throws IndexOutOfBoundsException if a given tile index is out of bounds.
     * @throws ImagingOpException if an error occurred while computing the image.
     */
    @Override
    @SuppressWarnings({"UseSpecificCatch", "NestedSynchronizedStatement"})
    public synchronized Raster getTile(final int tileX, final int tileY) {
        checkTileIndex("tileX", minTileX, numXTiles, tileX);
        checkTileIndex("tileY", minTileY, numYTiles, tileY);
        final int tileIndex = (tileY - minTileY) * numXTiles + (tileX - minTileX);
        BitSet[] tileFilters;
        synchronized (sources) {
            tileFilters = updatedSourceTiles;
            updatedSourceTiles = null;
        }
        /*
         * If the tile needs to be computed, pretend that the source has changed.
         * Elements are initially null (meaning "no tile changed"), but non-null
         * elements will be created by `findDirtyTiles(…)` when needed.
         */
        if (tileFilters == null && !computedTiles.get(tileIndex)) {
            tileFilters = new BitSet[sources.length];
            registerSourceListeners();      // Does nothing if already registered.
        }
        if (tileFilters != null) {
            final var dirtyTiles = requestedTiles();
            dirtyTiles.set(tileIndex);
            dirtyTiles.andNot(computedTiles);
            try {
                findDirtyTiles(dirtyTiles, tileFilters);
            } catch (TransformException e) {
                final int n = tiles.length;
                dirtyTiles.set(0, n);       // Recompute everything.
                computedTiles.clear();
                allSourcesChanged(tileFilters);
                Logging.unexpectedException(ImageUtilities.LOGGER, AggregatedImage.class, "getTile", e);
            }
            if (!dirtyTiles.isEmpty()) try {
                // Execute the aggregation now, possibly using many threads.
                final Rectangle areaOfInterest = pixelBounds(dirtyTiles);
                final var planner = Planner.split(sources, tileFilters,
                        MathTransforms.translation(
                                -(areaOfInterest.x + minX),
                                -(areaOfInterest.y + minY)));
                final var scanner = new SourceScanner(planner, 0, areaOfInterest);
                createTiles(scanner.run(), scanner, dirtyTiles);
            } catch (ImagingOpException e) {
                throw e;
            } catch (Exception cause) {
                final var e = new ImagingOpException(cause.getLocalizedMessage());
                e.initCause(Exceptions.unwrap(cause));
                throw e;
            }
        }
        Raster tile = tiles[tileIndex];
        if (tile == null) {
            tile = emptyTiles.create(new Point(
                    ImageUtilities.tileToPixelX(this, tileX),
                    ImageUtilities.tileToPixelY(this, tileY)));
        }
        return tile;
    }

    /**
     * Creates the tiles from the data computed by {@code SourceScanner}.
     * The data layout is described in {@link SourceScanner#call()}.
     *
     * @param  data        row-major results of the aggregation of source images, separated in chunks.
     * @param  scanner     the scanner which computed the data, used for the layout of chunks.
     * @param  dirtyTiles  tiles in this image to recreate.
     */
    private void createTiles(final double[][] data, final SourceScanner scanner, final BitSet dirtyTiles) {
        final int chunkCellStride = effectiveNumBands * NUM_ACCUMULATORS;
        final var bounds = new Rectangle(CHUNK_SIZE, CHUNK_SIZE);
        final double[] fillValues = filler.asDoubles();
        final double[] samples = fillValues.clone();
        final var writable = new WriteAdapter(
                sampleModel,
                new Rectangle(minX, minY, width, height),
                new Point(minTileX, minTileY),
                tiles, dirtyTiles);

        for (int i=0; i<data.length; i++) {
            final double[] dataChunk = data[i];
            if (dataChunk != null) {
                data[i] = null;
                scanner.getChunkLocation(i, bounds);
                try (WritablePixelIterator it = new PixelIterator.Builder()
                            .setIteratorOrder(SequenceType.LINEAR)
                            .setRegionOfInterest(bounds)
                            .createWritable(writable))
                {
                    // Should always be zero because the first chunck starts inside the image, but check anyway.
                    int valueIndex = ((it.lowerY - bounds.y)  * CHUNK_SIZE
                                   +  (it.lowerX - bounds.x)) * chunkCellStride;
                    final int toNextRow = (bounds.x + CHUNK_SIZE - it.upperX) * chunkCellStride;
                    while (it.next()) {
                        if (it.isBeginningOfNewRow()) {
                            valueIndex += toNextRow;
                        }
                        if (writable.isCurrentTileDirty) {
                            for (int j=0; j < effectiveNumBands; j++) {
                                // The two values counted by `NUM_ACCUMULATORS`.
                                final double sum = dataChunk[valueIndex++];
                                final double num = dataChunk[valueIndex++];
                                samples[j] = (num != 0) ? sum/num : fillValues[j];
                            }
                            it.setPixel(samples);
                        } else {
                            valueIndex += chunkCellStride;      // Skip the pixel without writing it.
                        }
                    }
                }
            }
        }
        computedTiles.or(dirtyTiles);   // Flag all requested tiles as computed.
        /*
         * Notify the listeners only after all chunks have been written, because the same tile may be
         * overlapped by many chunks. Notifying after each chunk would report the same tile many times.
         */
        writable.fireTilesUpdated();
    }

    /**
     * An adapter for allowing {@link WritablePixelIterator} to write in this image.
     * This adapter also maintains a flag about whether the currently traversed tile
     * should be written. Non-dirty tiles should not be modified because all needed
     * source tiles may not have been scanned.
     */
    private final class WriteAdapter extends WritableTiledImage {
        /**
         * Whether the current tile should be updated.
         * If {@code false}, {@link AggregatedImage} shall not update the current tile.
         * Skipping such tiles is necessary otherwise their content would be corrupted because
         * of incomplete aggregated data when only a subset of the sources have been scanned.
         * This flag is updated when the pixel iterator moves from one tile to another.
         */
        boolean isCurrentTileDirty;

        /**
         * Row-major indexes of dirty tiles, or {@code null} if all tiles need to be computed.
         */
        private final BitSet dirtyTiles;

        /**
         * Indexes of tiles which are updated, together with whether to notify the listener.
         * The values are {@code false} when a tile is created for the first time.
         */
        private final Map<Point, Boolean> updatedTiles;

        /**
         * Creates a new adapter for writing the tiles of the enclosing aggregated image.
         * This is an adapter for allowing the use of {@link WritablePixelIterator}.
         */
        WriteAdapter(final SampleModel sampleModel,
                     final Rectangle   bounds,
                     final Point       minTile,
                     final WritableRaster[] tiles,
                     final BitSet dirtyTiles)
        {
            super(null, null, sampleModel, bounds, minTile, tiles);
            this.dirtyTiles = dirtyTiles;
            updatedTiles = new LinkedHashMap<>();
        }

        /**
         * Creates an initially empty tile filled with the fill value.
         */
        @Override
        protected WritableRaster createTile(final Point location) {
            final WritableRaster tile = super.createTile(location);
            if (!filler.isFullyZero) filler.fill(tile);
            return tile;
        }

        /**
         * Gets a writable tile and set the flag saying whether this tile should be updated.
         * If {@link #isCurrentTileDirty} is {@code false} after the invocation of this method,
         * then the caller shall not update the current tile.
         */
        @Override
        public WritableRaster getWritableTile(final int tileX, final int tileY) {
            final int tileIndex = (tileY - minTileY) * numXTiles + (tileX - minTileX);
            isCurrentTileDirty = (dirtyTiles == null) || dirtyTiles.get(tileIndex);
            if (isCurrentTileDirty) {
                final boolean tileExists = (tiles[tileIndex] != null);
                if (updatedTiles.putIfAbsent(new Point(tileX, tileY), tileExists) == null && tileExists) {
                    AggregatedImage.this.fireTileUpdate(tileX, tileY, true);
                }
            }
            return super.getWritableTile(tileX, tileY);
        }

        /**
         * Notifies listeners after we are sure that the tile updates are finished.
         * We wait until the iteration finished because the same tiles may be acquired, released,
         * then acquired again many times, and we want to notify the listeners only once.
         */
        final void fireTilesUpdated() {
            for (final Map.Entry<Point, Boolean> entry : updatedTiles.entrySet()) {
                if (entry.getValue()) {
                    final Point tile = entry.getKey();
                    AggregatedImage.this.fireTileUpdate(tile.x, tile.y, false);
                }
            }
            updatedTiles.clear();
        }
    }

    /**
     * Prepares a plan of which source tiles will be taken by each background task.
     * For keeping memory consumption relatively low, it is important that each task
     * is specialized to one geographic area. We cannot avoid overlaps, but we need
     * to reduce them as much as possible.
     */
    private static final class Planner {
        /**
         * Number of divisions on each axis used for grouping tiles in the same region.
         * Must be a power of 2 because we use the bounding box divisions as a QuadTree.
         */
        static final int NUM_DIVS = 8;

        /**
         * One of the source images together with its "grid to <abbr>CRS</abbr>" transform.
         */
        final Source source;

        /**
         * Transforms from the source pixel coordinates to the area of interest specified at construction time.
         * This is the concatenation of {@link Source#fromSource2D} with the {@code targetToAOI} translation.
         */
        final MathTransform sourceToAOI;

        /**
         * Total number of tiles, regardless if they will be scanned or ignored.
         */
        private final int numTiles;

        /**
         * The row-major indexes of the {@linkplain #source} tiles to scan.
         * The length of each row is {@link RenderedImage#getNumXTiles()}.
         */
        private final BitSet tileFilter;

        /**
         * Center of source tiles in coordinates of the target image (the enclosing aggregated image).
         * Contains (<var>x</var>, <var>y</var>) tuples only for the tiles enumerated by {@link #tileFilter}.
         * This is computed at construction time and reset to {@code null} when no longer needed.
         */
        private double[] tileCenters;

        /**
         * Row-major indexes of the tiles to read in each sub-region of the bounding boxes.
         * The array length is {@value #NUM_DIVS} × {@value #NUM_DIVS}.
         * A null element means that there is no tile in that quadrant.
         */
        final BitSet[] tilesPerRegion;

        /**
         * Creates a new instance for planning which task will read which tiles of the given source.
         * This constructor computes the coordinates of the tiles enumerated in {@code tileFilter}.
         *
         * @param  source       the image for which to plan how to dispatch the computation on its tiles.
         * @param  tileFilter   row-major indexes of the tiles to scan.
         * @param  targetToAOI  translation from image coordinates to the region where to aggregate values.
         * @throws TransformException if an error occurred while computing tile coordinates in target space.
         */
        private Planner(final Source source, final BitSet tileFilter, final MathTransform targetToAOI) throws TransformException {
            this.source = source;
            this.tileFilter = tileFilter;
            final RenderedImage image = source.source;
            final int srcNumTileX = image.getNumXTiles();
            final int tileWidth   = image.getTileWidth();
            final int tileHeight  = image.getTileHeight();
            final double offsetX  = image.getTileGridXOffset() + (image.getMinTileX() + 0.5) * tileWidth;
            final double offsetY  = image.getTileGridYOffset() + (image.getMinTileY() + 0.5) * tileHeight;
            int i = tileFilter.cardinality() * BIDIMENSIONAL;
            tileCenters = new double[i];
            numTiles = Math.multiplyExact(image.getNumYTiles(), srcNumTileX);
            int srcTileIndex = numTiles;    // We will iterate in reverse order (this is more convenient).
            while ((srcTileIndex = previousTile(srcTileIndex)) >= 0) {
                tileCenters[--i] = offsetY + Math.multiplyFull(srcTileIndex / srcNumTileX, tileHeight);
                tileCenters[--i] = offsetX + Math.multiplyFull(srcTileIndex % srcNumTileX, tileWidth);
            }
            if (i != 0) {
                throw new ConcurrentModificationException();
            }
            source.fromSource.transform(tileCenters, 0, tileCenters, 0, tileCenters.length / BIDIMENSIONAL);
            sourceToAOI = MathTransforms.concatenate(source.fromSource2D, targetToAOI);
            tilesPerRegion = new BitSet[NUM_DIVS * NUM_DIVS];
        }

        /**
         * Returns the previous tile index.
         *
         * @param  srcTileIndex index after the first tile to search.
         * @return first (when searching backward) selected tile before {@code srcTileIndex}, or -1 if none.
         */
        private int previousTile(int srcTileIndex) {
            return tileFilter.previousSetBit(srcTileIndex - 1);
        }

        /**
         * Computes how to split the work for all source images.
         * First, this method computes the bounding box of all tiles of all sources.
         * The extent depends on which tiles are enumerated in {@link #tileFilter}.
         * Then, the box is divided in {@value #NUM_DIVS} segments along each axis.
         *
         * @param  sources      value of the {@link AggregatedImage#sources} field.
         * @param  tileFilters  row-major indexes of tiles to scan in each image.
         *         {@code null} element means that the source should be skipped.
         * @param  targetToAOI  translation from image coordinates to the region where to aggregate values.
         * @return tile coordinates in target space for each source image.
         * @throws TransformException if an error occurred while computing tile coordinates in target space.
         */
        private static Planner[] split(final Source[] sources, final BitSet[] tileFilters, final MathTransform targetToAOI)
                throws TransformException
        {
            int count = 0;
            var plans = new Planner[sources.length];
            double xmin = Double.POSITIVE_INFINITY;
            double ymin = Double.POSITIVE_INFINITY;
            double xmax = Double.NEGATIVE_INFINITY;
            double ymax = Double.NEGATIVE_INFINITY;
            for (int k=0; k<sources.length; k++) {
                final BitSet tileFilter = tileFilters[k];
                if (tileFilter != null) {
                    final var plan = new Planner(sources[k], tileFilter, targetToAOI);
                    final double[] tileCenters = plan.tileCenters;
                    for (int i = 0; i < tileCenters.length;) {
                        final double x = tileCenters[i++];
                        final double y = tileCenters[i++];
                        if (x < xmin) xmin = x;
                        if (x > xmax) xmax = x;
                        if (y < ymin) ymin = y;
                        if (y > ymax) ymax = y;
                    }
                    plans[count++] = plan;
                }
            }
            plans = ArraysExt.resize(plans, count);
            // Divise the bounding box as a QuadTree.
            final double scaleX  = NUM_DIVS / (xmax - xmin);
            final double scaleY  = NUM_DIVS / (ymax - ymin);
            for (final Planner plan : plans) {
                final double[] tileCenters = plan.tileCenters;
                int i = tileCenters.length;
                int srcTileIndex = plan.numTiles;
                while ((srcTileIndex = plan.previousTile(srcTileIndex)) >= 0) {
                    final int y = Math.max(0, Math.min(NUM_DIVS-1, (int) ((tileCenters[--i] - ymin) * scaleY)));
                    final int x = Math.max(0, Math.min(NUM_DIVS-1, (int) ((tileCenters[--i] - xmin) * scaleX)));
                    final int k = NUM_DIVS * y + x;
                    BitSet select = plan.tilesPerRegion[k];
                    if (select == null) {
                        // Doing the iteration in reverse order is a trick for getting the right capacity.
                        plan.tilesPerRegion[k] = select = new BitSet(srcTileIndex + 1);
                    }
                    select.set(srcTileIndex);
                }
                if (i != 0) {
                    throw new ConcurrentModificationException();
                }
                plan.tileCenters = null;    // Let the garbage collector do its work.
            }
            return plans;
        }
    }

    /**
     * A task for aggregating the values of source images. This class is not thread safe.
     * However, each {@code SourceScanner} instance can be subdivided into other instances
     * working on a subset of the images and tiles. Each sub-task can be executed
     * in a different thread and their results combined after task completion.
     *
     * <p><b>Design note:</b>
     * We do not use {@link java.util.concurrent.RecursiveTask} because the latter is designed
     * for a lot of small tasks, while we use a few large and potentially I/O bounded tasks.
     * Each task may create a lot of temporary arrays which need to be merged afterward,
     * so actually we cannot afford to create a lot of tasks (consume too much memory).</p>
     */
    private final class SourceScanner implements Callable<double[][]> {
        /**
         * The sources to scan, together with a plan for scanning them in order of sub-region.
         * It is important that each {@code SourceScanner} scans source tiles in the same area
         * of the target image as much as possible in order to reduce memory consumption.
         * Used as a lock for reading and writing in {@link Planner#tilesPerRegion} arrays.
         */
        private final Planner[] plans;

        /**
         * For each plan, the row-major indexes of the tiles to scan by this task.
         * Different {@code SourceScanner} will scan different tiles of the same plan.
         * If an array element is {@code null}, the plan is skipped.
         */
        private final BitSet[] plannedTiles;

        /**
         * Iterator over a square region of size {@value Planner#NUM_DIVS}.
         * Used for selecting in which region to scan source tiles.
         */
        private final SpaceFilling curve;

        /**
         * 0 for iterating from left to right, or {@code Planner.NUM_DIVS - 1} for iterating from right to left.
         */
        private final int xmask;

        /**
         * 0 for iterating from top to bottom, or {@code Planner.NUM_DIVS - 1} for iterating from bottom to top.
         */
        private final int ymask;

        /**
         * Whether the iteration over tiles is finished.
         */
        private boolean finished;

        /**
         * The region where to aggregate values, in pixel units relative to the image upper-left corner.
         * Source pixels are accumulated only in the part of their footprint which is inside this region.
         * This is the bounding box of the dirty tiles. Pixels outside that region would be discarded by
         * {@link #createTiles createTiles(…)} anyway, and accumulating them can consume a lot of memory
         * when a source tile has a large footprint in the target image (e.g. after a zoom-in).
         * This rectangle may be shared by many {@code SourceScanner}s and shall not be modified.
         *
         * @see #pixelBounds(BitSet)
         */
        private final Rectangle areaOfInterest;

        /**
         * Number of chunks in a row of the {@linkplain SourceScanner#areaOfInterest area of interest}.
         * This is the row length of the arrays returned by {@link #call()}.
         */
        private final int chunksPerRow;

        /**
         * Creates a new task initialized for aggregating tiles.
         * The actual calculation is performed by {@link #run()}.
         *
         * @param  plans  plan of the order in which to aggregate tiles, one per source image.
         * @param  order  iteration order as a number from 0 to 3 inclusive.
         * @param  aoi    pixel bounds (relative to image corner) of the region where to aggregate values.
         */
        SourceScanner(final Planner[] plans, final int order, final Rectangle aoi) {
            this.plans     = plans;
            plannedTiles   = new BitSet[plans.length];
            curve          = new RadialFromCorner(Planner.NUM_DIVS);
            xmask          = (order & 1) == 0 ? 0 : Planner.NUM_DIVS - 1;
            ymask          = (order & 2) == 0 ? 0 : Planner.NUM_DIVS - 1;
            areaOfInterest = aoi;
            chunksPerRow   = JDK18.ceilDiv(aoi.width, CHUNK_SIZE);
        }

        /**
         * Returns the total number of chunks needed for covering the
         * {@linkplain SourceScanner#areaOfInterest area of interest}.
         * This is the length of the arrays returned by {@link #call()}.
         */
        private int numChunks() {
            return Math.multiplyExact(chunksPerRow, JDK18.ceilDiv(areaOfInterest.height, CHUNK_SIZE));
        }

        /**
         * Gets the location of a chunk and stores it in the given rectangle.
         * This method does not change the width and height of the rectangle.
         *
         * @param i       index of the chunk for which to set the location.
         * @param bounds  rectangle where to set the <var>x</var> and <var>y</var> coordinates.
         */
        final void getChunkLocation(final int i, final Rectangle bounds) {
            bounds.x = (i % chunksPerRow) * CHUNK_SIZE + (areaOfInterest.x + minX);
            bounds.y = (i / chunksPerRow) * CHUNK_SIZE + (areaOfInterest.y + minY);
        }

        /**
         * Fetches the next set of tiles to scan for each plan.
         * The result is written in the {@link #plannedTiles} array.
         *
         * @return whether {@link #plannedTiles} contains at least one non-null element after this method call.
         */
        private boolean nextPlannedTiles() {
            boolean foundAny = false;
            if (!finished) {
                synchronized (plans) {
                    do {
                        final int k = (curve.x() ^ xmask) + Planner.NUM_DIVS * (curve.y() ^ ymask);
                        for (int i = 0; i < plans.length; i++) {
                            final Planner plan = plans[i];
                            foundAny |= (plannedTiles[i] = plan.tilesPerRegion[k]) != null;
                            plan.tilesPerRegion[k] = null;
                        }
                        if (!curve.next()) {
                            finished = true;
                            break;
                        }
                    } while (!foundAny);
                }
            }
            return foundAny;
        }

        /**
         * Number of values in each chunk. This is the length of the arrays to create
         * in the second dimension of {@link #call()} return values.
         */
        private int accumulatorValuesPerChunk() {
            return CHUNK_SIZE * CHUNK_SIZE * NUM_ACCUMULATORS * effectiveNumBands;
        }

        /**
         * Iterates over the tiles of source images and aggregates their pixel values in a temporary array.
         * The aggregation result is returned in separate arrays of aggregated values for each target tiles.
         * The index in the first {@code double[][]} array dimension is chunk index in a row-major fashion.
         * Rows have a length of {@link #chunksPerRow} and the first chunk has its upper-left corner at the
         * upper-left corner of the {@linkplain SourceScanner#areaOfInterest area of interest}.
         * The index in the second array dimension is the sample value index with <var>y</var> pixel coordinate
         * varying slowest, then <var>x</var> pixel coordinate, then band index, then accumulator index
         * for a total length of {@link #accumulatorValuesPerChunk()}.
         *
         * <p>This method is invoked by executor and should not be invoked directly.
         * For starting the calculation, invoke {@link #run()} instead.</p>
         *
         * @return row-major results of the aggregation of source images, separated in chunks.
         * @throws TransformException if an error occurred while transforming coordinates.
         */
        @Override
        public double[][] call() throws TransformException {
            final double[][] data = new double[numChunks()][];
            final double[] sourcePixelCorners = new double[BIDIMENSIONAL * 2];  // Bounds of a single source pixel in target coordinates.
            final int chunkValueStride = effectiveNumBands * NUM_ACCUMULATORS;
            final int width  = areaOfInterest.width;
            final int height = areaOfInterest.height;
            do {
                for (int planIndex = 0; planIndex < plans.length; planIndex++) {
                    final BitSet tilesToScan = plannedTiles[planIndex];
                    if (tilesToScan == null) {
                        continue;
                    }
                    final Planner planner = plans[planIndex];
                    final RenderedImage source = planner.source.source;
                    final MathTransform sourceToAOI = planner.sourceToAOI;
                    final var coordinates = new double[2][(source.getTileWidth() + 1) * BIDIMENSIONAL];
                    final int srcMinX     = source.getMinX();
                    final int srcMinY     = source.getMinY();
                    final int srcMaxX     = Math.addExact(srcMinX, source.getWidth());
                    final int srcMaxY     = Math.addExact(srcMinY, source.getHeight());
                    final int srcMinTileX = source.getMinTileX();
                    final int srcMinTileY = source.getMinTileY();
                    final int srcNumTileX = source.getNumXTiles();
                    /*
                     * About to iterate over the tiles of a single image, or a subset of those tiles.
                     * It may be a subset because of division of tasks to compute in parallel,
                     * or because only some source tiles have changed.
                     */
                    int srcTileIndex = Math.multiplyExact(srcNumTileX, source.getNumYTiles());
                    while ((srcTileIndex = tilesToScan.previousSetBit(srcTileIndex - 1)) >= 0) {
                        /*
                         * We will iterate over all pixels of a single tile of a source image,
                         * clipped to the image bounds because tiles in the last row and column
                         * may extend beyond the image. For each pixel, coordinates of 4 corners
                         * will be transformed to coordinates of a bounding box in target image
                         * (conceptually, actual implementation tries to be more efficient).
                         */
                        final Raster tile = source.getTile(srcMinTileX + (srcTileIndex % srcNumTileX),
                                                           srcMinTileY + (srcTileIndex / srcNumTileX));
                        final int numBands = Math.min(tile.getNumBands(), effectiveNumBands);
                        final int xmin     = Math.max(srcMinX, tile.getMinX());
                        final int ymin     = Math.max(srcMinY, tile.getMinY());
                        final int xmax     = Math.min(srcMaxX, Math.addExact(tile.getMinX(), tile.getWidth()));
                        final int ymax     = Math.min(srcMaxY, Math.addExact(tile.getMinY(), tile.getHeight()));
                        final int scanline = xmax - xmin + 1;       // +1 because xmax will be inclusive.
                        double[]  xyBottom = coordinates[ymax & 1];
                        for (int i=0, x=xmin; x <= xmax; x++) {     // Really the <= comparator.
                            xyBottom[i++] = x;
                            xyBottom[i++] = ymax;       // Bottom side of the last row of pixels.
                        }
                        sourceToAOI.transform(xyBottom, 0, xyBottom, 0, scanline);
                        double[] sampleValues = null;
                        for (int y = ymax; --y >= ymin;) {
                            final double[] xyTop = coordinates[y & 1];
                            for (int i=0, x=xmin; x <= xmax; x++) {     // Really the <= comparator.
                                xyTop[i++] = x;
                                xyTop[i++] = y;
                            }
                            sourceToAOI.transform(xyTop, 0, xyTop, 0, scanline);
                            for (int i=0, x=xmin; x<xmax; x++) {        // Now the < comparator (exclusive bound).
                                /*
                                 * At this point, we can have values in all bands of one pixel of the source image.
                                 * Find which pixels of that target image are overlapped by the source image pixel.
                                 * There are potentially many pixels.
                                 */
                                for (int j = 0; j < sourcePixelCorners.length;) {
                                    final double v00 = xyTop   [i];
                                    final double v10 = xyTop   [i + BIDIMENSIONAL];
                                    final double v11 = xyBottom[i + BIDIMENSIONAL];
                                    final double v01 = xyBottom[i];
                                    sourcePixelCorners[j++] = Math.min(Math.min(v00, v10), Math.min(v01, v11));
                                    sourcePixelCorners[j++] = Math.max(Math.max(v00, v10), Math.max(v01, v11));
                                    i++;    // After we have done x, move to y.
                                }
                                final int lowerX = Math.max(0,      (int) (Math.floor(sourcePixelCorners[0])));
                                final int lowerY = Math.max(0,      (int) (Math.floor(sourcePixelCorners[2])));
                                final int upperX = Math.min(width,  (int) (Math.ceil (sourcePixelCorners[1])));
                                final int upperY = Math.min(height, (int) (Math.ceil (sourcePixelCorners[3])));
                                if (lowerX < upperX && lowerY < upperY) {
                                    sampleValues = tile.getPixel(x, y, sampleValues);
                                    for (int py=lowerY; py<upperY; py++) {
                                        final double weightY = Math.min(sourcePixelCorners[3], py + 1)
                                                             - Math.max(sourcePixelCorners[2], py);
                                        assert weightY > 0 && weightY <= 1: weightY;
                                        final int chunkIndexBase = (py / CHUNK_SIZE) * chunksPerRow;
                                        final int cellIndexBase  = (py % CHUNK_SIZE) * CHUNK_SIZE;
                                        for (int px=lowerX; px<upperX; px++) {
                                            final double weightX = Math.min(sourcePixelCorners[1], px + 1)
                                                                 - Math.max(sourcePixelCorners[0], px);
                                            assert weightX > 0 && weightX <= 1: weightX;
                                            final double weight = weightX * weightY;
                                            final int cellIndex  = (px % CHUNK_SIZE) + cellIndexBase;
                                            final int chunkIndex = (px / CHUNK_SIZE) + chunkIndexBase;
                                            double[] dataChunk = data[chunkIndex];
                                            if (dataChunk == null) {
                                                data[chunkIndex] = dataChunk = new double[accumulatorValuesPerChunk()];
                                            }
                                            int valueIndex = cellIndex * chunkValueStride;
                                            for (int j=0; j<numBands; j++) {
                                                final double value = sampleValues[j];
                                                if (!Double.isNaN(value)) {
                                                    dataChunk[valueIndex++] += weight * value;
                                                    dataChunk[valueIndex++] += weight;
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            xyBottom = xyTop;
                        }
                    }
                }
            } while (nextPlannedTiles());
            return data;
        }

        /**
         * Runs the aggregation.
         *
         * @return row-major results of the aggregation of source images, separated in chunks.
         * @throws TransformException if an error occurred while transforming coordinates.
         * @throws ExecutionException if an error occurred in one of the background tasks launched by this method.
         * @throws InterruptedException if the current thread was interrupted while waiting for other threads.
         */
        final double[][] run() throws TransformException, InterruptedException, ExecutionException {
            final var parallelTasks = new ArrayList<Future<double[][]>>(3);
            if (parallel) {
                for (int order = 1; order <= 3; order++) {
                    parallelTasks.add(CommonExecutor.instance().submit(new SourceScanner(plans, order, areaOfInterest)));
                }
            }
            final double[][] data = call();
            /*
             * At this point, we finished to compute aggregations for all source images and tiles assigned
             * to this thread. More aggregations may have been computed in parallel by background threads.
             * Merges the data computed by other threads with the data computed by this thread.
             * The loop is executed only if parallel computation was enabled.
             */
            for (final Future<double[][]> fork : parallelTasks) {
                if (CommonExecutor.unschedule(fork)) {
                    continue;       // Never started, so it never took any region.
                }
                final double[][] other = fork.get();
                for (int i=0; i<other.length; i++) {
                    final double[] otherTile = other[i];
                    if (otherTile != null) {
                        other[i] = null;
                        final double[] dataChunk = data[i];
                        if (dataChunk == null) {
                            data[i] = otherTile;
                        } else {
                            for (int j = otherTile.length; --j >= 0;) {
                                dataChunk[j] += otherTile[j];
                            }
                        }
                    }
                }
            }
            return data;
        }
    }

    /**
     * Invoked when a tile of a source image has been updated.
     * The tile identified by the arguments may be scanned again the next time that {@link #getTile(int, int)} is
     * invoked, together with other source images and tiles involved in the same aggregation as the updated tile.
     *
     * @param source  the image that own the tile which has been updated.
     * @param tileX   the <var>x</var> index of the tile that has been updated.
     * @param tileY   the <var>y</var> index of the tile that has been updated.
     *
     * @see ComputedImage#sourceTileChanged(RenderedImage, int, int)
     */
    @Override
    protected void sourceTileChanged(final RenderedImage source, int tileX, int tileY) {
        tileX -= source.getMinTileX();
        tileY -= source.getMinTileY();
        if ((tileX | tileY) >= 0) {     // Paranoiac check.
            final int srcNumTileX = source.getNumXTiles();
            if (tileX < srcNumTileX && tileY < source.getNumYTiles()) {
                for (int imageIndex = 0; imageIndex < sources.length; imageIndex++) {
                    if (sources[imageIndex].source == source) {
                        synchronized (sources) {
                            BitSet[] sourcesToScan = updatedSourceTiles;
                            if (sourcesToScan == null) {
                                updatedSourceTiles = sourcesToScan = new BitSet[sources.length];
                            }
                            BitSet tilesToScan = sourcesToScan[imageIndex];
                            if (tilesToScan == null) {
                                sourcesToScan[imageIndex] = tilesToScan = new BitSet();
                            }
                            tilesToScan.set(tileY * srcNumTileX + tileX);
                        }
                        break;
                    }
                }
            }
        }
    }

    /**
     * Marks all tile filters as if all tiles of all source images had changed.
     * This is used as a conservative fallback when a smaller set of changes cannot be computed.
     *
     * @param  tileFilters  for each source image, the row-major indexes of the tiles to scan.
     */
    private void allSourcesChanged(final BitSet[] tileFilters) {
        for (int i=0; i<tileFilters.length; i++) {
            final RenderedImage source = sources[i].source;
            final int n = Math.multiplyExact(source.getNumXTiles(), source.getNumYTiles());
            BitSet tileFilter = tileFilters[i];
            if (tileFilter == null) {
                tileFilters[i] = tileFilter = new BitSet(n);
            }
            tileFilter.set(0, n);
        }
    }

    /**
     * Finds which tiles of this image need to be computed after the specified changes in source images.
     * The given {@code dirtyTiles} set is updated in place, with additional bits set but no bit cleared.
     * In addition, updates the given {@code sourcesToScan} for scanning all sources overlapping the dirty tiles.
     *
     * @param  dirtyTiles     row-major indexes of the dirty tiles in this image.
     * @param  sourcesToScan  for each source image, the row-major indexes of the tiles to scan. May be updated.
     * @throws TransformException if the bounds of a tile cannot be computed.
     */
    private void findDirtyTiles(final BitSet dirtyTiles, final BitSet[] sourcesToScan) throws TransformException {
        final var oneTile = new Rectangle(1, 1);
        final var limit = new Rectangle(minTileX, minTileY, numXTiles, numYTiles);
        for (int imageIndex = 0; imageIndex < sourcesToScan.length; imageIndex++) {
            final BitSet tilesToScan = sourcesToScan[imageIndex];
            if (tilesToScan != null) {
                final MathTransform2D fromSource = sources[imageIndex].fromSource2D;
                final RenderedImage source = sources[imageIndex].source;
                final int srcMinTileX = source.getMinTileX();
                final int srcMinTileY = source.getMinTileY();
                final int srcNumTileX = source.getNumXTiles();
                for (int srcTileIndex = 0; (srcTileIndex = tilesToScan.nextSetBit(srcTileIndex)) >= 0; srcTileIndex++) {
                    oneTile.x = srcMinTileX + (srcTileIndex % srcNumTileX);
                    oneTile.y = srcMinTileY + (srcTileIndex / srcNumTileX);
                    Rectangle bounds = ImageUtilities.tilesToPixels(source, oneTile);
                    Shapes2D.transform(fromSource, bounds, bounds);
                    bounds = ImageUtilities.pixelsToTiles(this, bounds);
                    bounds = bounds.intersection(limit);
                    bounds.x -= minTileX;
                    bounds.y -= minTileY;
                    setInRect(dirtyTiles, bounds, numXTiles);
                }
            }
        }
        /*
         * Found all dirty tiles in this image. Now perform the reverse operation:
         * flags all source tiles that overlap with the dirty tiles.
         */
        for (int imageIndex = 0; imageIndex < sourcesToScan.length; imageIndex++) {
            final MathTransform2D toSource = sources[imageIndex].fromSource2D.inverse();
            final RenderedImage source = sources[imageIndex].source;
            final int srcMinTileX = source.getMinTileX();
            final int srcMinTileY = source.getMinTileY();
            final int srcNumTileX = source.getNumXTiles();
            limit.setBounds(srcMinTileX, srcMinTileY, srcNumTileX, source.getNumYTiles());
            BitSet tilesToScan = sourcesToScan[imageIndex];
            for (int tileIndex = 0; (tileIndex = dirtyTiles.nextSetBit(tileIndex)) >= 0; tileIndex++) {
                oneTile.x = minTileX + (tileIndex % numXTiles);
                oneTile.y = minTileY + (tileIndex / numXTiles);
                Rectangle bounds = ImageUtilities.tilesToPixels(this, oneTile);
                Shapes2D.transform(toSource, bounds, bounds);
                bounds = ImageUtilities.pixelsToTiles(source, bounds);
                bounds = bounds.intersection(limit);
                bounds.x -= srcMinTileX;
                bounds.y -= srcMinTileY;
                if (!bounds.isEmpty()) {
                    if (tilesToScan == null) {
                        sourcesToScan[imageIndex] = tilesToScan = new BitSet();
                    }
                    setInRect(tilesToScan, bounds, srcNumTileX);
                }
            }
        }
    }

    /**
     * Sets the bits in {@code tiles} for all tiles in the given rectangle.
     * The origin of the given rectangle is tiles first tile, not the minimum tile indices.
     *
     * @param tiles     the bit set where to set some bits in a row-major fashion.
     * @param bounds    bounds of the bits to set, in units of tile indices.
     * @param scanline  the row length.
     */
    private static void setInRect(final BitSet tiles, final Rectangle bounds, final int scanline) {
        if (!bounds.isEmpty()) {
            for (int y = bounds.y + bounds.height; --y >= bounds.y;) {
                final int base = y * scanline + bounds.x;
                tiles.set(base, base + bounds.width);
            }
        }
    }

    /**
     * Notifies this image that tiles will be requested soon in the given region.
     * If a call to {@link #getTile(int, int)} needs to compute tiles, all tiles in
     * regions specified by calls to {@code prefetch(…)} will be computed together.
     *
     * @param  tiles  indices of the tiles which will be prefetched.
     * @return handler on which to invoke {@code dispose()} after the prefetch operation
     *         completed (successfully or not), or {@code null} if none.
     *
     * @see ImageProcessor#prefetch(RenderedImage, Rectangle)
     * @see #areaOfInterest(Rectangle)
     */
    @Override
    final Disposable prefetch(Rectangle tiles) {
        tiles = tiles.intersection(new Rectangle(minTileX, minTileY, numXTiles, numYTiles));
        tiles.x -= minTileX;
        tiles.y -= minTileY;
        synchronized (this.tiles) {
            if (requestedTiles == null) {
                requestedTiles = new BitSet();
            }
            setInRect(requestedTiles, tiles, numXTiles);
        }
        return null;
    }

    /**
     * Returns the row-major indices of tiles requested by user.
     * This is the union of tiles requested by calls to {@link #prefetch(Rectangle)}.
     * If the {@code prefetch(…)} method has not been invoked, assumes that all tiles are requested.
     * The returned set can be modified by the caller (and actually should be modified for including
     * tiles to recompute because of changes in sources and for excluding the {@link #computedTiles}).
     * The previous set of requested tiles recorded in this {@code AggregatedImage} is cleared.
     *
     * @return tiles requested by users, or all tiles if no explicit request has been done.
     */
    private BitSet requestedTiles() {
        BitSet dirtyTiles;
        synchronized (this.tiles) {
            dirtyTiles = requestedTiles;
            requestedTiles = null;
        }
        if (dirtyTiles == null) {
            final int n = tiles.length;
            dirtyTiles = new BitSet(n);
            dirtyTiles.set(0, n);   // Assume that all tiles are requested.
        }
        return dirtyTiles;
    }

    /**
     * Notifies this image that tiles will be requested inside the given region.
     * Invoking this method is optional. If this method is not invoked, the first
     * call to {@link #getTile(int, int)} will cause the calculation of all tiles.
     * If this method is invoked, the next call to {@link #getTile(int, int)} will
     * compute only the tiles that intersect the given region, at the cost of wasted
     * computation if a tile outside this region is requested later.
     *
     * <p>This method can be invoked many times for specifying many regions.
     * Overlapping regions are okay. Out-of-bounds or empty regions are ignored.
     * The specified regions are discarded after the tiles have been computed.
     * Therefore, it is recommended to always invoke this method before any
     * sequence of {@link #getTile(int, int)} calls if the region is known.</p>
     *
     * <p>An alternative to this method is to invoke
     * {@link ImageProcessor#prefetch(RenderedImage, Rectangle)}.
     * The results are similar, except that this method only records a hint
     * while {@code prefetch(…)} forces immediate computation.</p>
     *
     * @param  region  pixel coordinates of the region of interest.
     *
     * @see ImageProcessor#prefetch(RenderedImage, Rectangle)
     */
    public void areaOfInterest(final Rectangle region) {
        prefetch(ImageUtilities.pixelsToTiles(this, region));
    }

    /**
     * Advises this image that its tiles will no longer be requested.
     * This method removes all tiles from the cache and stops observation
     * of {@link java.awt.image.WritableRenderedImage} sources.
     * This image should not be used anymore after this method call.
     */
    @Override
    public synchronized void dispose() {
        Arrays.fill(tiles, null);
        updatedSourceTiles = null;
        requestedTiles = null;
        computedTiles.clear();
        unregisterSourceListeners();
    }
}
