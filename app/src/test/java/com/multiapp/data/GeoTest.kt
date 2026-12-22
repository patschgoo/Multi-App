package com.multiapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeoTest {
    @Test fun coordinates() {
        val want = 52.5163 to 13.3777
        listOf("52.5163, 13.3777", "52,5163; 13,3777", "52.5163° N, 13.3777° E", "geo:52.5163,13.3777?z=15", "geo:0,0?q=52.5163,13.3777(Tor)",
            "https://www.google.com/maps/place/Tor/@52.51,13.37,17z/data=!3m1!4b1!4m6!3d52.5163!4d13.3777", "https://maps.google.com/?q=52.5163,13.3777",
            "https://www.google.com/maps/search/?api=1&query=52.5163%2C13.3777", "https://www.openstreetmap.org/#map=17/52.5163/13.3777",
            "https://www.openstreetmap.org/?mlat=52.5163&mlon=13.3777").forEach { assertEquals(it, want, Geo.parse(it)) }
        assertEquals(-33.86 to 151.21, Geo.parse("33.86 S, 151.21 E")); assertEquals(40.71 to -74.01, Geo.parse("40.71 N, 74.01 W"))
        listOf("", "Postfiliale", "12.05.2026", "7,67 13", "99.5, 13.2", "https://maps.app.goo.gl/abc").forEach { assertNull(it, Geo.parse(it)) }
    }
    @Test fun distances() {
        assertEquals(504_000.0, Geo.meters(52.52, 13.405, 48.137, 11.575), 1500.0)
        val (a, b) = Geo.shift(52.52, 13.405, 300.0, 400.0)
        assertEquals(500.0, Geo.meters(52.52, 13.405, a, b), 1.0)
        assertEquals("150 m", Geo.distance(152.0)); assertEquals("1,5 km", Geo.distance(1500.0))
    }
}
