package com.dua3.meja.ui.fx;

import com.dua3.utility.data.Color;
import com.dua3.utility.math.geometry.AffineTransformation2f;
import com.dua3.utility.math.geometry.Dimension2f;
import com.dua3.utility.math.geometry.Rectangle2f;
import com.dua3.utility.math.geometry.Vector2f;
import com.dua3.utility.text.Alignment;
import com.dua3.utility.text.RichTextBuilder;
import com.dua3.utility.text.Style;
import com.dua3.utility.text.VerticalAlignment;
import com.dua3.utility.ui.Graphics;
import com.dua3.utility.ui.HAnchor;
import com.dua3.utility.ui.VAnchor;
import javafx.application.Platform;
import javafx.scene.canvas.Canvas;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
        runOnFxThread(() -> {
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
        });
    }

    @Test
    void skipsOffscreenRunsAndContinuesOnTheNextExplicitLine() throws Exception {
        runOnFxThread(() -> {
            String prefix = "Hidden on the left";
            String visible = "Part of this run is visible";
            String next = "Next line is visible";
            var text = new RichTextBuilder()
                    .append(prefix).push(Style.COLOR, Color.RED).append(visible).pop(Style.COLOR)
                    .append("Hidden on the right").push(Style.COLOR, Color.BLUE).append("Also hidden\n").pop(Style.COLOR)
                    .append(prefix).push(Style.COLOR, Color.RED).append(next).pop(Style.COLOR)
                    .toRichText();

            try (var g = new CountingGraphics(new Canvas(240, 64))) {
                var fontUtil = g.getFontUtil();
                var font = g.getFont();
                float prefixWidth = fontUtil.getTextDimension(prefix, font).width();
                float visibleWidth = fontUtil.getTextDimension(visible, font).width();
                var clip = new Rectangle2f(prefixWidth + 4, 0, visibleWidth / 2, 64);

                g.drawWithTextClip(clip, () -> clip, () -> g.renderText(Vector2f.of(0, 0), text,
                        HAnchor.LEFT, VAnchor.TOP, Alignment.LEFT, VerticalAlignment.TOP, Dimension2f.of(240, 64),
                        Graphics.TextWrapping.NO_WRAP, 0, Graphics.TextRotationMode.ROTATE_AND_TRANSLATE));

                assertEquals(List.of(visible, next), g.draws.stream().map(Draw::text).toList());
                assertEquals(prefixWidth, g.draws.getFirst().x(), 0.001);
                assertEquals(prefixWidth, g.draws.getLast().x(), 0.001);
                assertTrue(g.draws.getLast().y() > g.draws.getFirst().y());
                assertEquals(1, g.clips);
                assertEquals(1, g.resets);
            }
        });
    }

    private static void runOnFxThread(Runnable draw) throws Exception {
        var task = new FutureTask<Void>(draw, null);
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    private record Draw(String text, float x, float y) {}

    private static class CountingGraphics extends FxCellGraphics {
        private final List<Draw> draws = new ArrayList<>();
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

        @Override
        public void drawText(CharSequence text, float x, float y) {
            draws.add(new Draw(text.toString(), x, y));
            super.drawText(text, x, y);
        }
    }
}
