package com.dua3.meja.ui;

import com.dua3.meja.model.BorderStyle;
import com.dua3.meja.model.Cell;
import com.dua3.meja.model.CellStyle;
import com.dua3.meja.model.Direction;
import com.dua3.meja.model.FillPattern;
import com.dua3.meja.model.HAlign;
import com.dua3.meja.model.Row;
import com.dua3.meja.model.VAlign;
import com.dua3.utility.data.Color;
import com.dua3.utility.math.geometry.Rectangle2f;
import com.dua3.utility.text.Alignment;
import com.dua3.utility.text.RichText;
import com.dua3.utility.text.VerticalAlignment;
import com.dua3.utility.ui.Graphics;
import com.dua3.utility.ui.HAnchor;
import com.dua3.utility.ui.VAnchor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;
import java.util.function.Supplier;

/**
 * The CellRenderer class is responsible for rendering cells in a {@link SheetView}.
 */
public class CellRenderer {
    private static final Logger LOGGER = LogManager.getLogger(CellRenderer.class);

    private final SheetViewDelegate delegate;

    /**
     * Create new CellRenderer instance.
     *
     * @param delegate the delegate object that provides necessary information about the {@link SheetView} for which cells are to be rendered
     */
    public CellRenderer(SheetViewDelegate delegate) {
        this.delegate = delegate;
    }

    private SheetViewDelegate getDelegate() {
        return delegate;
    }

    /**
     * Draws a cell on the graphics object. The cell is composed of three parts:
     * background, border, and foreground.
     *
     * @param g    the graphics object on which to draw the cell
     * @param cell the cell to draw
     */
    public void drawCell(Graphics g, Cell cell) {
        drawCellBackground(g, cell);
        drawCellBorder(g, cell);
        drawCellForeground(g, cell);
    }

    /**
     * Draws empty cells first so their backgrounds cannot cover text overflowing from occupied cells.
     *
     * @param g the graphics object on which to draw the cells
     * @param cells the cells to draw
     */
    public void drawCells(Graphics g, List<Cell> cells) {
        for (Cell cell : cells) {
            if (cell.isEmpty()) {
                drawCell(g, cell);
            }
        }
        for (Cell cell : cells) {
            if (!cell.isEmpty()) {
                drawCell(g, cell);
            }
        }
    }

    /**
     * Draw the cell background.
     *
     * @param cell cell to draw
     */
    private void drawCellBackground(Graphics g, Cell cell) {
        Rectangle2f cr = getCellRect(cell);

        CellStyle style = cell.getCellStyle();
        FillPattern pattern = style.getFillPattern();

        if (pattern == FillPattern.NONE) {
            return;
        }

        if (pattern != FillPattern.SOLID) {
            g.setFill(style.getFillBgColor());
            g.fillRect(cr);
        }

        g.setFill(style.getFillFgColor());
        g.fillRect(cr);
    }

    /**
     * Draw the cell border.
     *
     * @param cell cell to draw
     */
    private void drawCellBorder(Graphics g, Cell cell) {
        Rectangle2f cr = getCellRect(cell);

        // draw border
        for (Direction d : Direction.values()) {
            BorderStyle b = cell.getEffectiveBorderStyle(d);

            if (!b.isNone()) {
                g.setStroke(b.color(), b.width() * delegate.get1PxWidthInPoints());

                switch (d) {
                    case NORTH -> g.strokeLine(cr.xMin(), cr.yMin(), cr.xMax(), cr.yMin());
                    case EAST -> g.strokeLine(cr.xMax(), cr.yMin(), cr.xMax(), cr.yMax());
                    case SOUTH -> g.strokeLine(cr.xMin(), cr.yMax(), cr.xMax(), cr.yMax());
                    case WEST -> g.strokeLine(cr.xMin(), cr.yMin(), cr.xMin(), cr.yMax());
                }
            }
        }
    }

    /**
     * Draw cell foreground.
     *
     * @param cell cell to draw
     */
    private void drawCellForeground(Graphics g, Cell cell) {
        if (cell.isEmpty()) {
            return;
        }

        Rectangle2f textRect = getCellRect(cell).addMargin(-getPaddingX(), -getPaddingY());
        Supplier<Rectangle2f> clip = cell.getCellStyle().isStyleWrapping()
                ? () -> textRect
                : () -> getOverflowClip(cell, textRect);
        drawCellText(g, textRect, clip, () -> renderCellContent(g, cell, textRect));
    }

    private Rectangle2f getOverflowClip(Cell cell, Rectangle2f textRect) {
        Row row = cell.getRow();
        int first = cell.getColumnNumber();
        int end = first + cell.getHorizontalSpan();
        int columnCount = delegate.getColumnCount();
        HAlign alignment = cell.getCellStyle().effectiveHAlign(cell.getCellType());
        while (alignment != HAlign.ALIGN_LEFT && first > 0 && isEmpty(row, first - 1)) {
            first--;
        }
        while (alignment != HAlign.ALIGN_RIGHT && end < columnCount && isEmpty(row, end)) {
            end++;
        }

        float paddingX = getPaddingX();
        float left = delegate.getColumnPos(first) + paddingX;
        float right = delegate.getColumnPos(end) - paddingX;
        return new Rectangle2f(left, textRect.yMin(), right - left, textRect.height());
    }

    /**
     * Draws cell text with the option to determine its overflow area on demand.
     *
     * @param g the graphics object on which to draw the text
     * @param textRect the rectangle within the cell padding
     * @param clip the supplier of the full clipping rectangle, including any allowed overflow
     * @param draw the text drawing operation
     */
    protected void drawCellText(Graphics g, Rectangle2f textRect, Supplier<Rectangle2f> clip, Runnable draw) {
        Rectangle2f bounds = clip.get();
        if (bounds.width() > 0 && bounds.height() > 0) {
            withClip(g, bounds, draw);
        }
    }

    /**
     * Draws a cell foreground within the given clipping rectangle.
     *
     * @param g the graphics object on which to draw the foreground
     * @param clip the clipping rectangle
     * @param draw the foreground drawing operation
     */
    protected void withClip(Graphics g, Rectangle2f clip, Runnable draw) {
        g.clip(clip);
        try {
            draw.run();
        } finally {
            g.resetClip();
        }
    }

    private static boolean isEmpty(Row row, int column) {
        return row.getCellIfExists(column).map(Cell::getLogicalCell).map(Cell::isEmpty).orElse(true);
    }

    private void renderCellContent(Graphics g, Cell cell, Rectangle2f r) {
        CellStyle cs = cell.getCellStyle();

        Alignment hAlign;
        HAnchor hAnchor;
        HAlign alignment = cs.effectiveHAlign(cell.getCellType());
        switch (alignment) {
            case ALIGN_LEFT -> {
                hAlign = Alignment.LEFT;
                hAnchor = HAnchor.LEFT;
            }
            case ALIGN_CENTER -> {
                hAlign = Alignment.CENTER;
                hAnchor = HAnchor.CENTER;
            }
            case ALIGN_RIGHT -> {
                hAlign = Alignment.RIGHT;
                hAnchor = HAnchor.RIGHT;
            }
            case ALIGN_DISTRIBUTED -> {
                hAlign = Alignment.DISTRIBUTE;
                hAnchor = HAnchor.LEFT;
            }
            case ALIGN_JUSTIFY -> {
                hAlign = Alignment.JUSTIFY;
                hAnchor = HAnchor.LEFT;
            }
            default -> throw new IllegalStateException(alignment.name() + " not allowed here");
        }

        VerticalAlignment vAlign;
        VAnchor vAnchor;
        VAlign verticalAlignment = cs.getVAlign();
        switch (verticalAlignment) {
            case ALIGN_TOP -> {
                vAlign = VerticalAlignment.TOP;
                vAnchor = VAnchor.TOP;
            }
            case ALIGN_MIDDLE -> {
                vAlign = VerticalAlignment.MIDDLE;
                vAnchor = VAnchor.MIDDLE;
            }
            case ALIGN_BOTTOM -> {
                vAlign = VerticalAlignment.BOTTOM;
                vAnchor = VAnchor.BOTTOM;
            }
            case ALIGN_DISTRIBUTED, ALIGN_JUSTIFY -> {
                vAlign = VerticalAlignment.DISTRIBUTED;
                vAnchor = VAnchor.TOP;
            }
            default -> throw new IllegalStateException("unsupported vertical alignment: " + verticalAlignment.name());
        }

        RichText text = cell.getAsText(delegate.getLocale());
        Graphics.TextWrapping wrapping = cs.isStyleWrapping() ? Graphics.TextWrapping.WRAP : Graphics.TextWrapping.NO_WRAP;
        g.setFont(cs.getFont());

        short rotation = cs.getRotation();
        double angle = -rotation * Math.PI / 180;

        g.renderText(
                r.min(), text, hAnchor, vAnchor, hAlign, vAlign, r.getDimension(), wrapping,
                angle, Graphics.TextRotationMode.ROTATE_AND_TRANSLATE
        );
    }

    /**
     * Get the horizontal padding.
     *
     * @return horizontal padding
     */
    public float getPaddingX() {
        return getDelegate().getPaddingX();
    }

    /**
     * Get the vertical padding.
     *
     * @return vertical padding
     */
    public float getPaddingY() {
        return getDelegate().getPaddingY();
    }

    /**
     * Get the grid color.
     *
     * @return the grid color
     */
    public Color getGridColor() {
        return getDelegate().getGridColor();
    }

    /**
     * Get the cell rectangle.
     *
     * @param cell the cell
     * @return the cell rectangle
     */
    private Rectangle2f getCellRect(Cell cell) {
        return getDelegate().getCellRect(cell);
    }

    /**
     * Draw frame around current selection.
     *
     * @param g    graphics object used for drawing
     * @param cell the cell to render
     */
    public void drawSelection(Graphics g, Cell cell) {
        LOGGER.trace("drawSelection()");

        Cell lc = cell.getLogicalCell();
        float strokeWidth = delegate.getSelectionStrokeWidth();
        Rectangle2f r = getCellRect(lc).addMargin(-strokeWidth / 2.0f);

        g.setStroke(delegate.getSelectionColor(), strokeWidth * delegate.get1PxWidthInPoints());
        g.strokeRect(r);

        if (strokeWidth > 1) {
            g.setStroke(delegate.getSelectionColor().brighter(), delegate.get1PxWidthInPoints());
            g.strokeRect(r.addMargin(-delegate.get1PxWidthInPoints() * strokeWidth / 2));
            g.setStroke(delegate.getSelectionColor().darker(), delegate.get1PxWidthInPoints());
            g.strokeRect(r.addMargin(delegate.get1PxWidthInPoints() * strokeWidth / 2));
        }
    }
}
