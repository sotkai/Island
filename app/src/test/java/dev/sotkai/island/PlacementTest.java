package dev.sotkai.island;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlacementTest {
    @Test public void bothSizesAreClampedInsideCutoutsAndBars() {
        Placement portrait = new Placement(7, 72, 1073, 2260);
        assertEquals(390, portrait.x(500, 300));
        assertEquals(72, portrait.y(-10, 300));
        assertEquals(1960, portrait.y(1100, 300));
        assertEquals(7, portrait.x(1000, 1066));
        assertEquals(7, portrait.x(500, 1200));
        assertEquals(500, portrait.saveX(20, 1066));
    }

    @Test public void dragPositionSurvivesResize() {
        Placement p = new Placement(0, 30, 400, 800);
        int right = p.saveX(300, 100);
        int nearBottom = p.saveY(700, 50);
        assertEquals(1000, right);
        assertEquals(700, p.y(nearBottom, 50));
        Placement landscape = new Placement(36, 0, 800, 360);
        assertEquals(420, landscape.x(right, 380));
        assertEquals(9, landscape.y(nearBottom, 350));
    }
}
