package com.xiongx9527.fw.plus.ai.base.store.vector;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FilterPushdownTest {

    @Test
    void fullySupportedChecksEveryNode() {
        Filter filter = Filter.builder().eq("tenant", 1).contains("name", "ab").build();
        Set<Filter.Op> all = EnumSet.of(Filter.Op.AND, Filter.Op.EQ, Filter.Op.CONTAINS);

        assertTrue(FilterPushdown.fullySupported(filter, all));
        assertFalse(FilterPushdown.fullySupported(filter, EnumSet.of(Filter.Op.EQ)));
    }

    @Test
    void candidateLimitAmplifiesOnFallback() {
        assertEquals(10, FilterPushdown.candidateLimit(10, true));
        assertEquals(200, FilterPushdown.candidateLimit(10, false));
        assertEquals(1000, FilterPushdown.candidateLimit(100, false));
    }

    @Test
    void translatorReturnsNullForUnsupportedOperator() {
        Filter filter = Filter.builder().contains("name", "ab").build();
        assertNull(FilterExpressions.toMilvus(filter));
        assertNotNull(FilterExpressions.toPgVector(filter));
    }
}
