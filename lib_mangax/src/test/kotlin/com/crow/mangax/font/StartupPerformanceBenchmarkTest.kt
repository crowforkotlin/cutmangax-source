package com.crow.mangax.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.math.ceil

class StartupPerformanceBenchmarkTest {
    @Test
    fun cachedFontManifestParsing() {
        assumeTrue(System.getenv("CMX_BENCHMARK") == "1")
        val fonts =
            (0 until 64).joinToString(",") { index ->
                """{"id":"font-$index","files":[{"fileName":"File.ttf","tag":"v1"}],"i18n":{"en":{"name":"Font $index"}}}"""
            }
        val locks =
            (0 until 64).joinToString(",") { index ->
                """"font-$index/File.ttf":{"size":1024,"sha256":"${"a".repeat(64)}","weight":400}"""
            }
        val manifest =
            """{"schemaVersion":2,"mirrors":["https://example.org/{tag}/{file}"],"fonts":[$fonts]}"""
        val lock = """{"schemaVersion":2,"files":{$locks}}"""

        fun parse() = MangaXFontManifest.parse(manifest, lock, listOf("en"))

        assertEquals(64, parse()?.size)
        assertEquals("Font 0", parse()?.first()?.name)
        assertNull(MangaXFontManifest.parse(manifest, "{}", listOf("en")))
        repeat(5) { consume(parse()?.size ?: 0) }
        val samples = LongArray(30)
        for (index in samples.indices) {
            val start = System.nanoTime()
            val result = parse()
            samples[index] = System.nanoTime() - start
            consume(result?.size ?: 0)
        }
        samples.sort()

        fun percentile(p: Double) = samples[(ceil(p * samples.size).toInt() - 1).coerceIn(samples.indices)]
        println(
            "CMXBench benchmark=startup-font-cache-parse rounds=${samples.size} " +
                "p50_ns=${percentile(0.50)} p95_ns=${percentile(0.95)}",
        )
    }

    private fun consume(value: Int) {
        sink = value
    }

    companion object {
        @Volatile
        private var sink = 0
    }
}
