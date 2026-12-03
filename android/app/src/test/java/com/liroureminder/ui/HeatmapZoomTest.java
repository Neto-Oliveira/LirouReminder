package com.liroureminder.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class HeatmapZoomTest {
    private static final int LIGHT_TEXT = 0xFFFFFFFF;
    private static final int DARK_TEXT = 0xFF13102B;

    @Test
    public void clampsZoomWithinSupportedRangeAndHandlesInvalidFloats() {
        assertEquals(HeatmapView.MIN_ZOOM, HeatmapView.clampZoom(0.1f), 0.0001f);
        assertEquals(HeatmapView.MIN_ZOOM, HeatmapView.clampZoom(-2.0f), 0.0001f);
        assertEquals(HeatmapView.MAX_ZOOM, HeatmapView.clampZoom(3.5f), 0.0001f);
        assertEquals(1.35f, HeatmapView.clampZoom(1.35f), 0.0001f);
        assertEquals(HeatmapView.DEFAULT_ZOOM, HeatmapView.clampZoom(Float.NaN), 0.0001f);
        assertEquals(HeatmapView.DEFAULT_ZOOM, HeatmapView.clampZoom(Float.POSITIVE_INFINITY), 0.0001f);
        assertEquals(HeatmapView.DEFAULT_ZOOM, HeatmapView.clampZoom(Float.NEGATIVE_INFINITY), 0.0001f);
    }

    @Test
    public void stepsZoomCleanlyAcrossPresetsAndIntermediatePinchValues() {
        assertEquals(1.25f, HeatmapView.stepZoom(1.0f, 1), 0.0001f);
        assertEquals(1.5f, HeatmapView.stepZoom(1.25f, 1), 0.0001f);
        assertEquals(1.75f, HeatmapView.stepZoom(1.5f, 1), 0.0001f);
        assertEquals(2.0f, HeatmapView.stepZoom(1.75f, 1), 0.0001f);
        assertEquals(2.0f, HeatmapView.stepZoom(2.0f, 1), 0.0001f);

        assertEquals(0.75f, HeatmapView.stepZoom(1.0f, -1), 0.0001f);
        assertEquals(0.75f, HeatmapView.stepZoom(0.75f, -1), 0.0001f);

        // From an intermediate pinch value, stepping snaps cleanly to next preset
        assertEquals(1.25f, HeatmapView.stepZoom(1.13f, 1), 0.0001f);
        assertEquals(1.0f, HeatmapView.stepZoom(1.13f, -1), 0.0001f);
        assertEquals(1.5f, HeatmapView.stepZoom(1.245f, 1), 0.0001f);
        assertEquals(1.13f, HeatmapView.stepZoom(1.13f, 0), 0.0001f);
    }

    @Test
    public void computesZoomPercentAndDayNumberThreshold() {
        assertEquals(75, HeatmapView.zoomPercent(0.75f));
        assertEquals(100, HeatmapView.zoomPercent(1.0f));
        assertEquals(135, HeatmapView.zoomPercent(1.35f));
        assertEquals(200, HeatmapView.zoomPercent(2.0f));

        assertFalse(HeatmapView.shouldShowDayNumbers(0.75f));
        assertFalse(HeatmapView.shouldShowDayNumbers(1.0f));
        assertFalse(HeatmapView.shouldShowDayNumbers(1.34f));
        assertTrue(HeatmapView.shouldShowDayNumbers(1.35f));
        assertTrue(HeatmapView.shouldShowDayNumbers(1.75f));
        assertTrue(HeatmapView.shouldShowDayNumbers(2.0f));
    }

    @Test
    public void scalesCellDimensionsProportionallyWithMinimumFloor() {
        assertEquals(11, HeatmapView.scaledDimension(14f, 0.75f, 1));
        assertEquals(14, HeatmapView.scaledDimension(14f, 1.0f, 1));
        assertEquals(28, HeatmapView.scaledDimension(14f, 2.0f, 1));
        assertEquals(1, HeatmapView.scaledDimension(0.4f, 0.75f, 1));
    }

    @Test
    public void preservesHorizontalScrollFocalPointAcrossZoomChanges() {
        // Viewport 400px, scrolled 200px -> focal point at viewport center is x=400 in content.
        // Scaling 1.0 -> 2.0 moves x=400 to x=800; keeping it at viewport center requires scrollX=600.
        int zoomedInScroll = HeatmapView.computeZoomedScrollX(
                200, 400f, 1.0f, 2.0f, 1600, 400
        );
        assertEquals(600, zoomedInScroll);

        // Scaling back 2.0 -> 1.0 from scrollX=600, focal x=800 returns to scrollX=200.
        int zoomedOutScroll = HeatmapView.computeZoomedScrollX(
                600, 800f, 2.0f, 1.0f, 800, 400
        );
        assertEquals(200, zoomedOutScroll);

        // Clamps safely to [0, maxScroll] and returns 0 when content fits inside viewport.
        assertEquals(0, HeatmapView.computeZoomedScrollX(50, 100f, 1.0f, 0.75f, 350, 400));
        assertEquals(100, HeatmapView.computeZoomedScrollX(300, 480f, 1.0f, 2.0f, 500, 400));
    }

    @Test
    public void selectsWcagAaContrastingDayNumberColorForAllLightAndDarkHeatmapTokens() {
        int[] lightPalette = {
                0xFFE8EBF5, // heatmap_not_scheduled
                0xFFD3D9EE, // heatmap_no_record
                0xFFB9C3E6, // heatmap_skipped
                0xFF758BFD, // heatmap_started
                0xFFFF8600, // heatmap_rescue
                0xFF27187E  // heatmap_completed
        };
        int[] darkPalette = {
                0xFF191633, // heatmap_not_scheduled
                0xFF2F2B54, // heatmap_no_record
                0xFF494378, // heatmap_skipped
                0xFF758BFD, // heatmap_started
                0xFFAEB8FE, // heatmap_rescue
                0xFFFF8600  // heatmap_completed
        };

        for (int bg : lightPalette) {
            int chosen = HeatmapView.contrastingTextColor(bg, LIGHT_TEXT, DARK_TEXT);
            double ratio = HeatmapView.contrastRatio(bg, chosen);
            assertTrue("Expected WCAG AA >= 4.5 for light bg " + Integer.toHexString(bg)
                    + ", got " + ratio, ratio >= 4.5d);
        }
        for (int bg : darkPalette) {
            int chosen = HeatmapView.contrastingTextColor(bg, LIGHT_TEXT, DARK_TEXT);
            double ratio = HeatmapView.contrastRatio(bg, chosen);
            assertTrue("Expected WCAG AA >= 4.5 for dark bg " + Integer.toHexString(bg)
                    + ", got " + ratio, ratio >= 4.5d);
        }

        // Verify expected specific polarities on key cells
        assertEquals(LIGHT_TEXT, HeatmapView.contrastingTextColor(0xFF27187E, LIGHT_TEXT, DARK_TEXT));
        assertEquals(DARK_TEXT, HeatmapView.contrastingTextColor(0xFFFF8600, LIGHT_TEXT, DARK_TEXT));
        assertEquals(DARK_TEXT, HeatmapView.contrastingTextColor(0xFF758BFD, LIGHT_TEXT, DARK_TEXT));
    }
}
