package com.multiapp.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class ForecastTest {
    private val day = LocalDate.of(2026, 12, 21)
    private fun fc(vararg codes: Pair<Int, Int>): Forecast {
        val hours = (0..23).map { h -> Forecast.Hour(day.atTime(h, 0), 1.0, codes.last { it.first <= h }.second, 80) }
        return Forecast(null, hours, mapOf(day to Forecast.Day(3.6, -0.7, 3, 80)))
    }
    private fun at(h: Int, m: Int = 20): LocalDateTime = day.atTime(h, m)

    @Test fun outlook() {
        assertEquals("ab 15 Uhr Schnee", fc(0 to 3, 15 to 73).outlook(at(9)))
        assertEquals("Regen bis 12 Uhr", fc(0 to 61, 12 to 2).outlook(at(9)))
        assertEquals("Schnee bis zum Abend", fc(0 to 3, 15 to 73).outlook(at(16)))
        assertEquals("sonnig", fc(0 to 0).outlook(at(9)))
        assertEquals("bewölkt", fc(0 to 61, 8 to 3).outlook(at(9)))
    }
    @Test fun degrees() {
        assertEquals("4° / −1°", Forecast.span(Forecast.Day(3.6, -0.7, 3, 0))); assertEquals("0°", Forecast.deg(-0.4))
    }
    @Test fun parses() {
        val f = Forecast.parse(JSONObject("""{"timezone":"Europe/Berlin","hourly":{"time":["2026-12-21T00:00","2026-12-21T01:00"],"temperature_2m":[1.5,null],"weather_code":[71,3],"precipitation_probability":[null,10]},
            "daily":{"time":["2026-12-21","2026-12-22"],"weather_code":[71,3],"temperature_2m_max":[4.1,null],"temperature_2m_min":[-1.2,0],"precipitation_probability_max":[90,null]}}"""))
        assertEquals(1, f.hours.size); assertEquals(setOf(day), f.days.keys); assertEquals("Europe/Berlin", f.zone?.id)
        assertEquals(Forecast.Sky.SNOW, Forecast.sky(f.hours[0].code))
    }
}
