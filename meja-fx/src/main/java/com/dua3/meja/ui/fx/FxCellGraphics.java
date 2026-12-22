package com.dua3.meja.ui.fx;

import com.dua3.utility.fx.FxFontUtil;
import com.dua3.utility.fx.FxGraphics;
import com.dua3.utility.fx.FxUtil;
import com.dua3.utility.math.geometry.AffineTransformation2f;
import com.dua3.utility.math.geometry.Rectangle2f;
import javafx.geometry.Bounds;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextBoundsType;
import org.jspecify.annotations.Nullable;

import java.util.function.Supplier;

/** JavaFX graphics that apply the cell text clip only when a text fragment needs it. */
class FxCellGraphics extends FxGraphics {
    private final GraphicsContext context;
    private @Nullable Text ink;
    private @Nullable Rectangle2f textClip;
    private @Nullable Supplier<Rectangle2f> overflowClip;
    private AffineTransformation2f clipTransform = AffineTransformation2f.identity();
    private boolean clipApplied;

    FxCellGraphics(Canvas canvas) {
        super(canvas);
        context = canvas.getGraphicsContext2D();
    }

    void drawWithTextClip(Rectangle2f textRect, Supplier<Rectangle2f> clip, Runnable draw) {
        if (textRect.height() <= 0) {
            return;
        }
        textClip = textRect;
        overflowClip = clip;
        clipTransform = getTransformation();
        try {
            draw.run();
        } finally {
            textClip = null;
            overflowClip = null;
            if (clipApplied) {
                clipApplied = false;
                resetClip();
            }
        }
    }

    @Override
    public void drawText(CharSequence text, float x, float y) {
        if (text.isEmpty()) {
            return;
        }

        String value = text.toString();
        var font = getFont();
        var fxFont = FxFontUtil.getInstance().convert(font);
        boolean decorated = font.isUnderline() || font.isStrikeThrough();
        boolean hasBackground = !font.getBackgroundColor().isTransparent();
        Rectangle2f clip = textClip;
        if (clip != null && !clipApplied) {
            Rectangle2f bounds = getInkBounds(value, fxFont, x, y, decorated, hasBackground);
            if (bounds != null && !contains(clip, bounds)) {
                applyClipIfNeeded(bounds, clip);
            }
        }

        if (decorated || hasBackground) {
            super.drawText(value, x, y);
        } else {
            // FxGraphics measures again to place backgrounds and decorations.
            context.setFont(fxFont);
            context.setFill(FxUtil.convert(font.getColor()));
            context.fillText(value, x, y);
        }
    }

    private void applyClipIfNeeded(Rectangle2f bounds, Rectangle2f clip) {
        Supplier<Rectangle2f> supplier = overflowClip;
        if (supplier != null) {
            clip = supplier.get();
            textClip = clip;
            overflowClip = null;
            if (contains(clip, bounds)) {
                return;
            }
        }

        // The text renderer may have translated or rotated after the cell set its clip.
        AffineTransformation2f textTransform = getTransformation();
        setTransformation(clipTransform);
        try {
            clip(clip);
            clipApplied = true;
        } finally {
            setTransformation(textTransform);
        }
    }

    private @Nullable Rectangle2f getInkBounds(String text, Font font, float x, float y,
                                              boolean decorated, boolean hasBackground) {
        Text probe = ink;
        if (probe == null) {
            probe = new Text();
            ink = probe;
        }
        probe.setFont(font);
        probe.setText(text);
        probe.setBoundsType(TextBoundsType.VISUAL);
        Bounds bounds = probe.getBoundsInLocal();
        float left = x + (float) bounds.getMinX();
        float right = x + (float) bounds.getMaxX();
        float top = y + (float) bounds.getMinY();
        float bottom = y + (float) bounds.getMaxY();

        // FxGraphics uses the logical bounds to paint backgrounds and text decorations.
        if (decorated || hasBackground) {
            probe.setBoundsType(TextBoundsType.LOGICAL);
            Bounds logical = probe.getBoundsInLocal();
            float halfStroke = decorated ? (float) (font.getSize() / 30) : 0;
            left = Math.min(left, x - halfStroke);
            right = Math.max(right, x + (float) logical.getWidth() + halfStroke);
            top = Math.min(top, y + (float) logical.getMinY() - halfStroke);
            bottom = Math.max(bottom, y + (float) logical.getMaxY() + halfStroke);
        } else {
            if (bounds.getWidth() <= 0 || bounds.getHeight() <= 0) {
                return null;
            }
        }
        return new Rectangle2f(left, top, right - left, bottom - top);
    }

    private boolean contains(Rectangle2f clip, Rectangle2f bounds) {
        AffineTransformation2f transform = getTransformation();
        if (!clipTransform.equals(AffineTransformation2f.identity())) {
            var inverse = clipTransform.inverse();
            if (inverse.isEmpty()) {
                return false;
            }
            transform = transform.append(inverse.get());
        }
        float left = bounds.xMin();
        float right = bounds.xMax();
        float top = bounds.yMin();
        float bottom = bounds.yMax();
        return clip.contains(transform.transform(left, top)) && clip.contains(transform.transform(right, top))
                && clip.contains(transform.transform(left, bottom)) && clip.contains(transform.transform(right, bottom));
    }

    @Override
    public void close() {
        super.close();
        // Balance the GraphicsContext.save() in the FxGraphics constructor.
        context.restore();
    }
}
