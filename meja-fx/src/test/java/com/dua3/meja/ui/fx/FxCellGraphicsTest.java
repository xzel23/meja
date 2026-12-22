package com.dua3.meja.ui.fx;

import com.dua3.utility.math.geometry.AffineTransformation2f;
import com.dua3.utility.math.geometry.Rectangle2f;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FxCellGraphicsTest {
    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Already started
        }
    }

    @Test
    void clipsOnlyWhenPositionedTextCrossesTheBoundary() throws Exception {
        var task = new FutureTask<Void>(() -> {
            Rectangle2f cell = new Rectangle2f(0, 0, 80, 28);
            var lookups = new AtomicInteger();
            Supplier<Rectangle2f> overflowClip = () -> {
                lookups.incrementAndGet();
                return new Rectangle2f(0, 0, 120, 28);
            };
            AffineTransformation2f sheetTransform = AffineTransformation2f.translate(10, 5);
            try (var g = new CountingGraphics(new Canvas(160, 42))) {
                g.setTransformation(sheetTransform);
                g.drawWithTextClip(cell, overflowClip, () -> g.drawText("Fits", 4, 20));
                g.setFont(g.getDefaultFont().withUnderline(true));
                g.drawWithTextClip(cell, overflowClip, () -> g.drawText("Underlined", 4, 20));
                g.setFont(g.getDefaultFont());
                assertEquals(0, lookups.get());
                assertEquals(0, g.clips);
                assertEquals(0, g.resets);

                g.drawWithTextClip(cell, overflowClip, () -> {
                    var textTransform = AffineTransformation2f.translate(75, 0).append(sheetTransform);
                    g.setTransformation(textTransform);
                    g.drawText("Fits", 4, 20);
                    assertEquals(1, lookups.get());
                    assertEquals(0, g.clips);
                    g.drawText("Text beyond the empty cell", 4, 20);
                    assertEquals(1, lookups.get());
                    assertEquals(1, g.clips);
                    assertEquals(textTransform, g.getTransformation());
                    g.drawText("Still overflowing", 4, 20);
                    assertEquals(1, g.clips);
                    g.setTransformation(sheetTransform);
                });
                assertEquals(1, g.resets);

                g.drawWithTextClip(cell, overflowClip, () -> g.drawText("Fits again", 4, 20));
                assertEquals(1, lookups.get());
                assertEquals(1, g.clips);
                assertEquals(1, g.resets);
            }
        }, null);
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    private static class CountingGraphics extends FxCellGraphics {
        private int clips;
        private int resets;

        CountingGraphics(Canvas canvas) {
            super(canvas);
        }

        @Override
        public void clip(Rectangle2f clip) {
            clips++;
            super.clip(clip);
        }

        @Override
        public void resetClip() {
            resets++;
            super.resetClip();
        }
    }
}
