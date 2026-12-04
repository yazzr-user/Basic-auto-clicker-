package com.example

import com.example.data.model.FareComparisonMode
import com.example.data.model.FareRule
import com.example.data.model.FullProfilePayload
import com.example.data.model.PowerMode
import com.example.data.model.RouteMatchMode
import com.example.data.model.RouteRule
import com.example.engine.ConditionEngine
import com.example.monitor.CostSimulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConditionAndSimulatorTest {

    @Test
    fun routeMatchingAndCurrencyNormalizationWork() {
        val rules = listOf(
            RouteRule("1", "Peelamedu", RouteMatchMode.CONTAINS, true),
            RouteRule("2", "RS Puram", RouteMatchMode.EXACT, true)
        )

        val matchedContains = ConditionEngine.findMatchingRoute(
            lines = listOf("Drop: Peelamedu Bypass"),
            combinedText = "Drop: Peelamedu Bypass",
            rules = rules
        )
        assertEquals("Peelamedu", matchedContains)

        val nonExact = ConditionEngine.findMatchingRoute(
            lines = listOf("RS Puram East"),
            combinedText = "RS Puram East",
            rules = rules
        )
        assertNull(nonExact)

        val exact = ConditionEngine.findMatchingRoute(
            lines = listOf("Pickup: Gandhipuram", "RS Puram"),
            combinedText = "Pickup: Gandhipuram\nRS Puram",
            rules = rules
        )
        assertEquals("RS Puram", exact)

        val fares = ConditionEngine.extractFares("Estimated Fare: INR 1,245.50", normalizeCurrency = true)
        assertTrue(fares.contains(1245.5))
    }

    @Test
    fun fareComparisonModesEvaluateCorrectly() {
        val minRule = FareRule(comparisonMode = FareComparisonMode.MINIMUM, minFare = 200.0)
        assertFalse(ConditionEngine.fareMatches(180.0, minRule))
        assertTrue(ConditionEngine.fareMatches(245.0, minRule))

        val rangeRule = FareRule(comparisonMode = FareComparisonMode.RANGE, minFare = 180.0, maxFare = 300.0)
        assertTrue(ConditionEngine.fareMatches(260.0, rangeRule))
        assertFalse(ConditionEngine.fareMatches(320.0, rangeRule))

        val exactRule = FareRule(comparisonMode = FareComparisonMode.EXACT, exactFare = 250.0)
        assertTrue(ConditionEngine.fareMatches(250.0, exactRule))
        assertFalse(ConditionEngine.fareMatches(255.0, exactRule))
    }

    @Test
    fun costSimulatorReturnsAllFourModes() {
        val estimates = CostSimulator.compareModes(
            profile = FullProfilePayload(id = "t", name = "Test"),
            powerMode = PowerMode.BALANCED,
            benchmarks = emptyList()
        )
        assertEquals(4, estimates.size)
        assertNotNull(estimates.firstOrNull { it.modeLabel.contains("Hybrid") })
        assertFalse(estimates.first().usesRealBenchmark)
    }
}
