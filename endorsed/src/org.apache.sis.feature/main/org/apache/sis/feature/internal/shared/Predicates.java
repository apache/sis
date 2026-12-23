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
package org.apache.sis.feature.internal.shared;

import java.io.Serializable;
import java.io.ObjectStreamException;
import java.util.function.Predicate;


/**
 * Static methods working to predicates.
 * Opportunistically implements a predicate returning a constant value.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public final class Predicates implements Predicate<Object>, Serializable {
    /** For cross-version compatibility. */
    private static final long serialVersionUID = 1910813521863091447L;

    /** A predicate which always returns {@code true}. */
    private static final Predicates TRUE = new Predicates(true);

    /** A predicate which always returns {@code false}. */
    private static final Predicates FALSE = new Predicates(false);

    /** The constant value returned by this predicate. */
    private final boolean value;

    /** Creates a new predicate with a constant value. */
    private Predicates(final boolean value) {
        this.value = value;
    }

    /**
     * Returns the constant value of this predicate.
     */
    @Override
    public boolean test(final Object t) {
        return value;
    }

    /**
     * Returns a predicates which always return the given value.
     *
     * @param  <T>    type of values expected by the predicate (ignored).
     * @param  value  the value to unconditionally return.
     * @return a predicate which always return the given value.
     */
    @SuppressWarnings("unchecked")
    public static <T> Predicate<T> of(final boolean value) {
        return (Predicate<T>) (value ? TRUE : FALSE);
    }

    /**
     * Returns the negation of this predicate.
     */
    @Override
    public Predicate<Object> negate() {
        return value ? FALSE : TRUE;
    }

    /**
     * Returns the result of this predicate {@code AND} the other predicate.
     */
    @Override
    public Predicate<Object> and(Predicate<? super Object> other) {
        return value ? other : FALSE;
    }

    /**
     * Returns the result of this predicate {@code OR} the other predicate.
     */
    @Override
    public Predicate<Object> or(Predicate<? super Object> other) {
        return value ? TRUE : other;
    }

    /**
     * Returns the constant value of this predicate.
     *
     * @return {@code "true"} or {@code "false"}.
     */
    @Override
    public String toString() {
        return Boolean.toString(value);
    }

    /**
     * Returns the canonical instance on deserialization.
     *
     * @return the unique instance for this filter.
     * @throws ObjectStreamException required by method signature but never thrown.
     */
    private Object readResolve() throws ObjectStreamException {
        return value ? TRUE : FALSE;
    }
}
