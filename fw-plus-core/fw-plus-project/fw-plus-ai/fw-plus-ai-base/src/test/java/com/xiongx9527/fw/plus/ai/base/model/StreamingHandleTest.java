package com.xiongx9527.fw.plus.ai.base.model;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StreamingHandleTest {

    @Test
    void interfaceHasOnlyCancelAndIsCancelled() {
        Method[] methods = StreamingHandle.class.getDeclaredMethods();
        assertEquals(2, methods.length);
        for (Method method : methods) {
            assertTrue("cancel".equals(method.getName()) || "isCancelled".equals(method.getName()));
        }
    }

    @Test
    void cancelFlipsFlag() {
        final AtomicBoolean flag = new AtomicBoolean();
        StreamingHandle handle = new StreamingHandle() {
            @Override
            public void cancel() {
                flag.set(true);
            }

            @Override
            public boolean isCancelled() {
                return flag.get();
            }
        };

        assertFalse(handle.isCancelled());
        handle.cancel();
        assertTrue(handle.isCancelled());
    }

    @Test
    void unsupportedCancelThrowsWithFeatureName() {
        StreamingHandle handle = new StreamingHandle() {
            @Override
            public void cancel() {
                throw new UnsupportedFeatureException("streaming.cancel");
            }

            @Override
            public boolean isCancelled() {
                return false;
            }
        };
        UnsupportedFeatureException ex = assertThrows(UnsupportedFeatureException.class, handle::cancel);
        assertEquals("streaming.cancel", ex.getFeature());
    }
}
