package com.crow.base.tools.extensions

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToastDedupPolicyTest {
    @Test
    fun blankMessageIsSkippedWithoutChangingLastState() {
        val policy = ToastDedupPolicy()

        assertFalse(policy.shouldShow("   \n\t", 0L))
        assertTrue(policy.shouldShow("内容", 100L))
        assertFalse(policy.shouldShow("内容", 200L))
    }

    @Test
    fun sameContentIsDeduplicatedInsideFixedWindow() {
        val policy = ToastDedupPolicy()

        assertTrue(policy.shouldShow("内容", 1_000L))
        assertFalse(policy.shouldShow("内容", 1_001L))
        assertFalse(policy.shouldShow("内容", 2_499L))
        assertTrue(policy.shouldShow("内容", 2_500L))
    }

    @Test
    fun duplicateCallsDoNotExtendWindow() {
        val policy = ToastDedupPolicy()

        assertTrue(policy.shouldShow("内容", 0L))
        assertFalse(policy.shouldShow("内容", 1_000L))
        assertFalse(policy.shouldShow("内容", 1_499L))
        assertTrue(policy.shouldShow("内容", 1_500L))
        assertFalse(policy.shouldShow("内容", 2_000L))
    }

    @Test
    fun differentContentIsAcceptedImmediately() {
        val policy = ToastDedupPolicy()

        assertTrue(policy.shouldShow("第一条", 0L))
        assertTrue(policy.shouldShow("第二条", 1L))
        assertTrue(policy.shouldShow("第一条", 2L))
        assertFalse(policy.shouldShow("第一条", 1_501L))
    }

    @Test
    fun charSequenceAndStringWithSameTextShareDedupState() {
        val policy = ToastDedupPolicy()

        assertTrue(policy.shouldShow("同样内容", 10L))
        assertFalse(policy.shouldShow(StringBuilder("同样内容"), 20L))
    }

    @Test
    fun longContentUsesBoundedKeyAndKeepsDifferentSuffixesDistinct() {
        val policy = ToastDedupPolicy()
        val prefix = "长".repeat(300)

        assertTrue(policy.shouldShow(prefix + "甲", 0L))
        assertFalse(policy.shouldShow(prefix + "甲", 100L))
        assertTrue(policy.shouldShow(prefix + "乙", 101L))
    }

    @Test
    fun resetClearsPreviousWindow() {
        val policy = ToastDedupPolicy()

        assertTrue(policy.shouldShow("内容", 0L))
        assertFalse(policy.shouldShow("内容", 100L))
        policy.reset()
        assertTrue(policy.shouldShow("内容", 101L))
    }
}
