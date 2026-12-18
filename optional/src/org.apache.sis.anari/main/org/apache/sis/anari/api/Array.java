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
package org.apache.sis.anari.api;

import java.lang.foreign.MemorySegment;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.apache.sis.anari.Anari;

/**
 * {@snippet lang=c :
 * typedef void* ANARIArray;
 * }
 *
 * @author Johann Sorel
 * @param <T> array sub class
 */
public class Array<T extends Array<T>> extends Object<T> {

    protected final DataType type;
    protected final long[] size;
    protected final long nbElement;
    protected MemorySegment lastMapPointer;

    public Array(Device device, MemorySegment pointer, DataType type, long ... numElement) {
        super(device, type, null, pointer);
        this.type = type;
        this.size = numElement;

        long nb = numElement[0];
        for (int i = 1; i < numElement.length; i++) {
            nb *= numElement[i];
        }
        nbElement = nb;
    }

    /**
     * Writes values in the mapped array memory.
     */
    @FunctionalInterface
    private interface Writer {
        void write(ByteBuffer buffer);
    }

    /**
     * Write in the array, mapping it first if needed. With {@code autoMapUnMap}, the array is unmapped
     * after the write, even if the write fails, so it is never left mapped by an error.
     *
     * @throws IllegalStateException if the array is not mapped and {@code autoMapUnMap} is false
     */
    private T write(boolean autoMapUnMap, Writer writer) throws Throwable {
        if (lastMapPointer == null) {
            if (!autoMapUnMap) throw new IllegalStateException("Array is not mapped");
            map();
        }
        try {
            //ANARI reads the values in the native byte order
            writer.write(lastMapPointer.asByteBuffer().order(ByteOrder.nativeOrder()));
        } finally {
            if (autoMapUnMap) unmap();
        }
        return (T) this;
    }

    /**
     * Set values in the array.
     *
     * @param autoMapUnMap true to automaticaly map/unmap array
     * @param datas to write in the array
     */
    public T set(boolean autoMapUnMap, byte ... datas) throws Throwable {
        return write(autoMapUnMap, buffer -> buffer.put(0, datas));
    }

    /**
     * Set values in the array.
     *
     * @param autoMapUnMap true to automaticaly map/unmap array
     * @param datas to write in the array
     */
    public T set(boolean autoMapUnMap, short ... datas) throws Throwable {
        return write(autoMapUnMap, buffer -> buffer.asShortBuffer().put(0, datas));
    }

    /**
     * Set values in the array.
     *
     * @param autoMapUnMap true to automaticaly map/unmap array
     * @param datas to write in the array
     */
    public T set(boolean autoMapUnMap, int ... datas) throws Throwable {
        return write(autoMapUnMap, buffer -> buffer.asIntBuffer().put(0, datas));
    }

    /**
     * Set values in the array.
     *
     * @param autoMapUnMap true to automaticaly map/unmap array
     * @param datas to write in the array
     */
    public T set(boolean autoMapUnMap, long ... datas) throws Throwable {
        return write(autoMapUnMap, buffer -> buffer.asLongBuffer().put(0, datas));
    }

    /**
     * Set values in the array.
     *
     * @param autoMapUnMap true to automaticaly map/unmap array
     * @param datas to write in the array
     */
    public T set(boolean autoMapUnMap, float ... datas) throws Throwable {
        return write(autoMapUnMap, buffer -> buffer.asFloatBuffer().put(0, datas));
    }

    /**
     * Set values in the array.
     *
     * @param autoMapUnMap true to automaticaly map/unmap array
     * @param datas to write in the array
     */
    public T set(boolean autoMapUnMap, double ... datas) throws Throwable {
        return write(autoMapUnMap, buffer -> buffer.asDoubleBuffer().put(0, datas));
    }

    /**
     * {@link Anari#mapArray(MemorySegment, MemorySegment) }
     */
    public MemorySegment map() throws AnariException, Throwable {
        if (lastMapPointer != null) throw new IllegalArgumentException("Array already mapped");
        try {
            lastMapPointer = device.library.anari.mapArray(device.getPointer(), getPointer());
            lastMapPointer = lastMapPointer.reinterpret(type.byteSize * nbElement);
            return lastMapPointer;
        } finally {
            device.checkForException();
        }
    }

    /**
     * {@link Anari#unmapArray(MemorySegment, MemorySegment)  }
     */
    public void unmap() throws AnariException, Throwable {
        try {
            device.library.anari.unmapArray(device.getPointer(), getPointer());
        } finally {
            device.checkForException();
            lastMapPointer = null;
        }
    }

}
