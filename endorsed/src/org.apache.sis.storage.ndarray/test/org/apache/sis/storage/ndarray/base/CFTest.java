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
package org.apache.sis.storage.ndarray.base;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

// Test dependencies
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.apache.sis.test.TestCase;


/**
 * Superficial verification of the {@link CF} constant values.
 * This test only verify consistency between field names and field values.
 * For verification of field values, see {@code AttributeNamesTest}.
 *
 * @author  Martin Desruisseaux (Geomatys)
 */
public final class CFTest extends TestCase {
    /**
     * Creates a new test case.
     */
    public CFTest() {
    }

    /**
     * Verifies the consistency between field names and field values.
     *
     * @throws ReflectiveOperationException if an error occurred during reflective operations.
     */
    @Test
    public void verifyConsistency() throws ReflectiveOperationException {
        for (Field field : CF.class.getFields()) {
            final String name = field.getName();
            assertTrue(Modifier.isStatic(field.getModifiers()), name);
            assertTrue(Modifier.isFinal (field.getModifiers()), name);
            assertEquals(name, field.get(null));
        }
    }
}
