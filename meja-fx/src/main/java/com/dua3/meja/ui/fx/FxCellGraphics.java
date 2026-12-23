package com.dua3.meja.ui.fx;

import com.dua3.utility.fx.FxFontUtil;
import com.dua3.utility.fx.FxGraphics;
import com.dua3.utility.fx.FxUtil;
import com.dua3.utility.math.geometry.AffineTransformation2f;
import com.dua3.utility.math.geometry.Dimension2f;
import com.dua3.utility.math.geometry.Rectangle2f;
import com.dua3.utility.math.geometry.Vector2f;
import com.dua3.utility.text.Alignment;
import com.dua3.utility.text.FragmentedText;
import com.dua3.utility.text.RichText;
import com.dua3.utility.text.VerticalAlignment;
import com.dua3.utility.ui.HAnchor;
import com.dua3.utility.ui.VAnchor;
import javafx.geometry.Bounds;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.text.Font;
import javafx.scene.text.Text;
import javafx.scene.text.TextBoundsType;
import org.jspecify.annotations.Nullable;

import java.util.List;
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

    @Override
    public void renderText(Vector2f pos, RichText text, HAnchor hAnchor, VAnchor vAnchor,
                           Alignment hAlign, VerticalAlignment vAlign, Dimension2f outputDimension,
                           TextWrapping wrapText, double angle, TextRotationMode mode) {
        if (textClip == null || wrapText != TextWrapping.NO_WRAP || angle != 0.0
                || mode != TextRotationMode.ROTATE_AND_TRANSLATE || !clipTransform.equals(getTransformation())) {
            super.renderText(pos, text, hAnchor, vAnchor, hAlign, vAlign, outputDimension, wrapText, angle, mode);
            return;
        }

        var font = getFont();
        if (text.isEmpty()) {
            return;
        }
        float width = outputDimension.width();
        float height = outputDimension.height();
        FragmentedText layout = FragmentedText.generateFragments(text, getFontUtil(), font, width, height,
                hAlign, vAlign, hAnchor, vAnchor, FragmentedText.NO_WRAP);
        if (layout.isEmpty()) {
            return;
        }
        Rectangle2f bounds = layout.getTextRec();
        // Match ROTATE_AND_TRANSLATE at zero rotation, keeping layout positions for skipped runs.
        float x = pos.x() + switch (hAnchor) {
            case LEFT -> -bounds.xMin();
            case CENTER -> width / 2 - bounds.xCenter();
            case RIGHT -> width - bounds.xMax();
        };
        float y = pos.y() + switch (vAnchor) {
            case TOP -> -bounds.yMin();
            case MIDDLE -> height / 2 - bounds.yCenter();
            case BOTTOM, BASELINE -> height - bounds.yMax();
        };

        try {
            for (List<FragmentedText.Fragment> line : layout.lines()) {
                drawUnwrappedLine(line, x, y);
            }
        } finally {
            setFont(font);
        }
    }

    private void drawUnwrappedLine(List<FragmentedText.Fragment> line, float x, float y) {
        int end = line.size();
        Rectangle2f clip = textClip;
        if (end > 0 && clip != null && x + line.getLast().x() >= clip.xMax()) {
            clip = resolveClip(clip);
            // Check ink at the right edge before dropping a trailing run. Its glyphs may overhang its origin.
            while (end > 0 && x + line.get(end - 1).x() >= clip.xMax()) {
                var fragment = line.get(end - 1);
                Rectangle2f inkBounds = getFragmentInkBounds(fragment, x);
                if (inkBounds != null && inkBounds.xMin() < clip.xMax()) {
                    break;
                }
                end--;
            }
        }
        for (int i = 0; i < end; i++) {
            var fragment = line.get(i);
            clip = textClip;
            float left = x + fragment.x();
            float right = left + fragment.w();
            if (clip != null && (right <= clip.xMin() || left >= clip.xMax())) {
                clip = resolveClip(clip);
                if (right <= clip.xMin() || left >= clip.xMax()) {
                    Rectangle2f inkBounds = getFragmentInkBounds(fragment, x);
                    if (inkBounds == null || inkBounds.xMax() <= clip.xMin() || inkBounds.xMin() >= clip.xMax()) {
                        continue;
                    }
                }
            }
            setFont(fragment.font());
            drawText(fragment.text(), left, y + fragment.y(), HAnchor.LEFT, VAnchor.TOP);
        }
    }

    private @Nullable Rectangle2f getFragmentInkBounds(FragmentedText.Fragment fragment, float x) {
        var font = fragment.font();
        return getInkBounds(fragment.text().toString(), FxFontUtil.getInstance().convert(font),
                x + fragment.x(), 0, font.isUnderline() || font.isStrikeThrough(),
                !font.getBackgroundColor().isTransparent());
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
        Rectangle2f resolved = resolveClip(clip);
        if (!resolved.equals(clip) && contains(resolved, bounds)) {
            return;
        }

        // The text renderer may have translated or rotated after the cell set its clip.
        AffineTransformation2f textTransform = getTransformation();
        setTransformation(clipTransform);
        try {
            clip(resolved);
            clipApplied = true;
        } finally {
            setTransformation(textTransform);
        }
    }

    private Rectangle2f resolveClip(Rectangle2f clip) {
        Supplier<Rectangle2f> supplier = overflowClip;
        if (supplier != null) {
            clip = supplier.get();
            textClip = clip;
            overflowClip = null;
        }
        return clip;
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
