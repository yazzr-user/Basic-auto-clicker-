package com.example.engine

import android.graphics.Rect
import com.example.data.model.ConditionalConfig
import com.example.data.model.FareComparisonMode
import com.example.data.model.FareRule
import com.example.data.model.RouteMatchMode
import com.example.data.model.RouteRule
import kotlin.math.abs

data class MatchedOfferResult(
    val containerId: String,
    val matchedRoute: String,
    val matchedFare: Double,
    val containerBounds: Rect,
    val offerSignature: String,
    val summaryText: String
)

object ConditionEngine {

    private val currencyRegex = Regex(
        """(?:₹|Rs\.?|INR|\$|€|£)?\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\.[0-9]{1,2})?|[0-9]+(?:\.[0-9]{1,2})?)""",
        RegexOption.IGNORE_CASE
    )

    private val explicitCurrencyFareRegex = Regex(
        """(?:(?:₹|Rs\.?|INR|\$|€|£)\s*([0-9,]+(?:\.[0-9]{1,2})?))|(?:([0-9,]+(?:\.[0-9]{1,2})?)\s*(?:₹|Rs\.?|INR|\$|€|£))""",
        RegexOption.IGNORE_CASE
    )

    fun evaluateContainers(
        containers: List<OfferTextContainer>,
        config: ConditionalConfig
    ): MatchedOfferResult? {
        val activeRoutes = config.routeRules
            .filter { it.enabled && it.keyword.isNotBlank() }
            .take(5)

        if (activeRoutes.isEmpty()) return null

        for (container in containers) {
            val matchedRoute = findMatchingRoute(container.texts, container.combinedText, activeRoutes)
                ?: continue

            val fares = extractFares(container.combinedText, config.fareRule.normalizeCurrency)
            val matchedFare = fares.firstOrNull { fareMatches(it, config.fareRule) } ?: continue

            val signature = "${matchedRoute.lowercase()}|$matchedFare|${container.combinedText.hashCode()}"
            return MatchedOfferResult(
                containerId = container.id,
                matchedRoute = matchedRoute,
                matchedFare = matchedFare,
                containerBounds = container.bounds,
                offerSignature = signature,
                summaryText = "Route '$matchedRoute' + Fare ${config.fareRule.currencySymbol}${matchedFare.toInt()}"
            )
        }
        return null
    }

    fun findMatchingRoute(
        lines: List<String>,
        combinedText: String,
        rules: List<RouteRule>
    ): String? {
        for (rule in rules) {
            val kw = rule.keyword.trim()
            if (kw.isEmpty()) continue
            when (rule.matchMode) {
                RouteMatchMode.EXACT -> {
                    val exactLine = lines.any { line ->
                        line.trim().equals(kw, ignoreCase = true) ||
                            line.split(",", "|", "·", "-", " to ").any { token ->
                                token.trim().equals(kw, ignoreCase = true)
                            }
                    }
                    if (exactLine) return kw
                }
                RouteMatchMode.CONTAINS -> {
                    if (combinedText.contains(kw, ignoreCase = true)) {
                        return kw
                    }
                }
            }
        }
        return null
    }

    fun extractFares(rawText: String, normalizeCurrency: Boolean): List<Double> {
        val cleaned = if (normalizeCurrency) {
            rawText
                .replace("Rs.", "₹", ignoreCase = true)
                .replace("Rs", "₹", ignoreCase = true)
                .replace("INR", "₹", ignoreCase = true)
                .replace("USD", "$", ignoreCase = true)
                .replace("EUR", "€", ignoreCase = true)
        } else {
            rawText
        }

        val results = mutableListOf<Double>()

        // Prioritize explicit currency-tagged amounts first
        explicitCurrencyFareRegex.findAll(cleaned).forEach { match ->
            val rawNum = (match.groupValues[1].ifEmpty { match.groupValues[2] })
                .replace(",", "")
                .trim()
            rawNum.toDoubleOrNull()?.let { value ->
                if (value in 1.0..1_000_000.0) results += value
            }
        }

        if (results.isNotEmpty()) return results.distinct()

        // Fallback: numeric values in fare-like range (ignoring tiny single-digit counts or huge IDs)
        currencyRegex.findAll(cleaned).forEach { match ->
            val rawNum = match.groupValues[1].replace(",", "").trim()
            rawNum.toDoubleOrNull()?.let { value ->
                if (value in 10.0..100_000.0) results += value
            }
        }
        return results.distinct()
    }

    fun fareMatches(amount: Double, rule: FareRule): Boolean {
        return when (rule.comparisonMode) {
            FareComparisonMode.EXACT -> abs(amount - rule.exactFare) <= 0.5
            FareComparisonMode.MINIMUM -> amount >= rule.minFare
            FareComparisonMode.MAXIMUM -> amount <= rule.maxFare
            FareComparisonMode.RANGE -> {
                val low = minOf(rule.minFare, rule.maxFare)
                val high = maxOf(rule.minFare, rule.maxFare)
                amount in low..high
            }
        }
    }
}
