package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class NavigationHintTest {

    @Test
    public void testGoogleMapsMeters() {
        NavigationHint hint = NavigationHint.parse(
                "com.google.android.apps.maps",
                false,
                "Через 320 м поверните налево",
                null
        );
        assertNotNull(hint);
        assertEquals("320\u00A0м", hint.distance);
        assertEquals(NavigationHint.Turn.LEFT, hint.turn);
    }

    @Test
    public void testWazeKilometers() {
        NavigationHint hint = NavigationHint.parse(
                "com.waze",
                false,
                "1.2 km • Take a right",
                null
        );
        assertNotNull(hint);
        assertEquals("1,2\u00A0км", hint.distance);
        assertEquals(NavigationHint.Turn.RIGHT, hint.turn);
    }

    @Test
    public void test2GISDistance() {
        NavigationHint hint = NavigationHint.parse(
                "dgis.maps.android",
                true,
                "In 150 m turn right",
                null
        );
        assertNotNull(hint);
        assertEquals("150\u00A0м", hint.distance);
        assertEquals(NavigationHint.Turn.RIGHT, hint.turn);
    }

    @Test
    public void testYandexMaps() {
        NavigationHint hint = NavigationHint.parse(
                "ru.yandex.yandexmaps",
                false,
                "Через 450 м",
                "поверните налево"
        );
        assertNotNull(hint);
        assertEquals("450\u00A0м", hint.distance);
        assertEquals(NavigationHint.Turn.LEFT, hint.turn);
    }

    @Test
    public void testYandexNavi() {
        NavigationHint hint = NavigationHint.parse(
                "ru.yandex.yandexnavi",
                false,
                null,
                "2,5 км — прямо"
        );
        assertNotNull(hint);
        assertEquals("2,5\u00A0км", hint.distance);
        assertEquals(NavigationHint.Turn.STRAIGHT, hint.turn);
    }

    @Test
    public void testUnknownTurnWithNavCategory() {
        NavigationHint hint = NavigationHint.parse(
                "com.example.unknown",
                true,
                "500 м",
                null
        );
        assertNotNull(hint);
        assertEquals("500\u00A0м", hint.distance);
        assertEquals(NavigationHint.Turn.UNKNOWN, hint.turn);
    }

    @Test
    public void testUnknownTurnWithoutNavCategory() {
        NavigationHint hint = NavigationHint.parse(
                "com.example.unknown",
                false,
                "500 м",
                null
        );
        assertNull(hint);
    }

    @Test
    public void testUturn() {
        NavigationHint hint = NavigationHint.parse(
                "com.google.android.apps.maps",
                false,
                "Make a U-turn in 200 m",
                null
        );
        assertNotNull(hint);
        assertEquals("200\u00A0м", hint.distance);
        assertEquals(NavigationHint.Turn.UTURN, hint.turn);
    }

    @Test
    public void testRoundabout() {
        NavigationHint hint = NavigationHint.parse(
                "com.waze",
                false,
                "Enter roundabout 800 м",
                null
        );
        assertNotNull(hint);
        assertEquals("800\u00A0м", hint.distance);
        assertEquals(NavigationHint.Turn.ROUNDABOUT, hint.turn);
    }

    @Test
    public void testKeepLeft() {
        NavigationHint hint = NavigationHint.parse(
                "com.google.android.apps.maps",
                false,
                "Keep left in 350 m",
                null
        );
        assertNotNull(hint);
        assertEquals("350\u00A0м", hint.distance);
        assertEquals(NavigationHint.Turn.KEEP_LEFT, hint.turn);
    }

    @Test
    public void testKeepRight() {
        NavigationHint hint = NavigationHint.parse(
                "ru.yandex.yandexnavi",
                false,
                "Держитесь правее через 1,8 км",
                null
        );
        assertNotNull(hint);
        assertEquals("1,8\u00A0км", hint.distance);
        assertEquals(NavigationHint.Turn.KEEP_RIGHT, hint.turn);
    }

    @Test
    public void testRejectTimeInMinutes() {
        NavigationHint hint = NavigationHint.parse(
                "com.google.android.apps.maps",
                false,
                "ETA in 4 min",
                null
        );
        assertNull(hint);
    }

    @Test
    public void testRejectDataSize() {
        NavigationHint hint = NavigationHint.parse(
                "com.google.android.apps.maps",
                false,
                "Downloaded 300 MB",
                null
        );
        assertNull(hint);
    }

    @Test
    public void testRejectSpeed() {
        NavigationHint hint = NavigationHint.parse(
                "com.google.android.apps.maps",
                false,
                "Current speed: 60 km/h",
                null
        );
        assertNull(hint);
    }

    @Test
    public void testRejectStopNavigation() {
        NavigationHint hint = NavigationHint.parse(
                "com.google.android.apps.maps",
                false,
                "Stop navigation",
                null
        );
        assertNull(hint);
    }

    @Test
    public void testRejectETA() {
        NavigationHint hint = NavigationHint.parse(
                "com.google.android.apps.maps",
                false,
                "ETA in 5 min",
                null
        );
        assertNull(hint);
    }

    @Test
    public void testRejectUnknownPackage() {
        NavigationHint hint = NavigationHint.parse(
                "com.example.randomapp",
                false,
                "Turn right in 100 m",
                null
        );
        assertNull(hint);
    }

    @Test
    public void testRejectNullPackage() {
        NavigationHint hint = NavigationHint.parse(
                null,
                true,
                "Turn right in 100 m",
                null
        );
        assertNull(hint);
    }

    @Test public void testRejectEmptyContent() {
        assertNull(NavigationHint.parse("com.waze", true, null, ""));
    }
}
