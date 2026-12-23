package com.dua3.meja.ui.fx;

import com.dua3.meja.model.Cell;
import com.dua3.meja.model.Row;
import com.dua3.meja.ui.CellRenderer;
import com.dua3.meja.ui.SegmentViewDelegate;
import com.dua3.meja.ui.SheetViewDelegate;
import com.dua3.utility.data.Color;
import com.dua3.utility.fx.FxUtil;
import com.dua3.utility.fx.PlatformHelper;
import com.dua3.utility.fx.controls.TiledCanvas;
import com.dua3.utility.math.geometry.Rectangle2f;
import com.dua3.utility.ui.Graphics;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.geometry.Rectangle2D;
import javafx.geometry.Side;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.Skin;
import javafx.scene.control.Skinnable;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.AnchorPane;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Rectangle;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * A custom cell implementation for rendering rows in a spreadsheet. It extends the IndexedCell class and overrides several methods to customize the appearance and behavior of the
 *  cell.
 */
public final class FxRow extends IndexedCell<FxRow.Index> {
    private static final Logger LOG = LogManager.getLogger(FxRow.class);

    /**
     * A container for rendering graphical content of a row in a sheet view.
     * The FxRowGraphics class is responsible for managing and displaying
     * the graphical representations of the left and right segments of a row
     * within a sheet. It uses two tiled canvases to separately handle these
     * segments and applies transformations to align and scale the content.
     * <p>
     * This class extends {@code AnchorPane}, providing layout functionality
     * for placing its graphical components.
     */
    public static final class FxRowGraphics extends AnchorPane {
        private final TiledCanvas left = new TiledCanvas();
        private final TiledCanvas right = new TiledCanvas();
        private final Group trailingGrid = new Group(new Rectangle(), new Rectangle());
        private final DoubleProperty viewportWidth = new SimpleDoubleProperty();
        private final FxRow row;
        private double rightContentWidth;

        FxRowGraphics(FxRow fxRow) {
            row = fxRow;
            trailingGrid.setManaged(false);
            trailingGrid.setMouseTransparent(true);
            getChildren().addAll(trailingGrid, right, left);

            right.translateXProperty().bind(
                    left.layoutXProperty()
                            .add(left.widthProperty())
                            .subtract(fxRow.fxSheetView.getHScrollbar().valueProperty()
                                    .multiply(fxRow.fxSheetView.sheetScaleXProperty())
                            )
            );
            viewportWidth.bind(fxRow.fxSegmentView.getFlow().widthProperty());
            viewportWidth.addListener(ignored -> requestLayout());
            right.translateXProperty().addListener(ignored -> requestLayout());
            sceneProperty().addListener((obs, oldScene, scene) -> {
                if (scene == null) {
                    left.paint(Rectangle2D.EMPTY);
                    right.paint(Rectangle2D.EMPTY);
                }
                requestLayout();
            });
        }

        void update(double leftWidth, double rightWidth, double height) {
            left.resize(leftWidth, height);
            rightContentWidth = rightWidth;
            left.setCanvasPainter((canvas, bounds) -> row.paint(Side.LEFT, canvas, bounds, left.getWidth()));
            right.setCanvasPainter((canvas, bounds) -> row.paint(Side.RIGHT, canvas, bounds, right.getWidth()));
            requestLayout();
        }

        @Override
        protected void layoutChildren() {
            double width = viewportWidth.get();
            double height = left.getHeight();
            double split = Math.min(width, left.getWidth());
            double rightX = right.getTranslateX();
            Index item = row.getItem();
            boolean dataRow = item != null && item.row() != null;
            double contentEnd = rightX + rightContentWidth;
            double gridStart = Math.max(split, contentEnd);
            if (dataRow && gridStart < width && height > 0) {
                layoutTrailingGrid(gridStart, contentEnd, width, height);
            } else {
                trailingGrid.setVisible(false);
            }
            // Column labels and the split line still extend across the viewport.
            right.resize(dataRow ? rightContentWidth : Math.max(rightContentWidth, width - rightX), height);
            left.paint(new Rectangle2D(0, 0, split, height));
            right.paint(new Rectangle2D(split - rightX, 0, width - split, height));
        }

        private void layoutTrailingGrid(double start, double contentEnd, double end, double height) {
            // The default grid beyond the last column needs no backing texture.
            SheetViewDelegate delegate = row.fxSheetView.getDelegate();
            Paint gridColor = FxUtil.convert(delegate.getGridColor());
            double columnWidth = delegate.getDefaultColumnWidthInPixels();
            var shapes = trailingGrid.getChildren();
            Rectangle background = (Rectangle) shapes.get(0);
            Rectangle bottom = (Rectangle) shapes.get(1);
            // At subpixel column widths the one-pixel grid lines cover the background.
            Paint backgroundColor = columnWidth <= 1 ? gridColor : FxUtil.convert(delegate.getBackground());
            positionRectangle(background, start, 0, end - start, height, backgroundColor);
            double bottomHeight = Math.min(0.5, height);
            positionRectangle(bottom, start, height - bottomHeight, end - start, bottomHeight, gridColor);

            int next = 2;
            if (columnWidth > 1) {
                double firstLine = contentEnd + Math.ceil((start - contentEnd) / columnWidth) * columnWidth;
                for (double x = firstLine; x - 0.5 < end; x += columnWidth) {
                    double leftEdge = Math.max(start, x - 0.5);
                    double rightEdge = Math.min(end, x + 0.5);
                    if (next == shapes.size()) {
                        shapes.add(new Rectangle());
                    }
                    positionRectangle((Rectangle) shapes.get(next++), leftEdge, 0, rightEdge - leftEdge, height, gridColor);
                }
            }
            shapes.remove(next, shapes.size());
            trailingGrid.setVisible(true);
        }

        private static void positionRectangle(Rectangle rectangle, double x, double y, double width, double height, Paint fill) {
            rectangle.setX(x);
            rectangle.setY(y);
            rectangle.setWidth(width);
            rectangle.setHeight(height);
            rectangle.setFill(fill);
        }
    }

    /**
     * The {@code Index} class is a record representing the position of a row within a table
     * or sheet-like structure. It encapsulates two distinct pieces of information:
     *
     * @param rowIndex  The internal index of the row, used to access the row from the filtered list of rows.
     * @param rowNumber The row number in the sheet
     * @param row       The row of the sheet.
     */
    public record Index(int rowIndex, int rowNumber, @Nullable Row row) {}

    private final FxSheetView fxSheetView;
    private final FxSegmentView fxSegmentView;

    private static final int ROW_INDEX_UNUSED = -1;
    private static final int ROW_INDEX_COLUMN_LABELS = -2;
    private static final int ROW_INDEX_SPLIT_LINE = -3;

    /**
     * A single row in a sheet view.
     *
     * @param fxSegmentView the segment view this instance belongs to
     */
    public FxRow(FxSegmentView fxSegmentView) {
        LOG.trace("instance created");

        this.fxSheetView = fxSegmentView.getSheetView();
        this.fxSegmentView = fxSegmentView;

        setText(null);
        FxRowGraphics fxrg = new FxRowGraphics(this);
        fxrg.prefWidthProperty().bind(widthProperty());
        setGraphic(fxrg);

        setOnMousePressed(this::onMousePressed);
        setOnMouseMoved(this::onMouseMoved);
        setOnMouseExited(evt -> fxSheetView.clearLinkCursor(this));
    }

    /**
     * Returns the height of a row in pixels.
     *
     * @return the height of the row in pixels
     */
    public float getRowHeightInPixels() {
        return fxSheetView.getDelegate().getScale().sy() * getRowHeightInPoints();
    }

    /**
     * Retrieves the width of a row in pixels for the specified side.
     *
     * @param side determines the segment for which to return the row width; the allowed values are {@link Side#LEFT}
     *             and {@link Side#RIGHT}
     * @return the width of the row in pixels for the specified side
     * @throws IllegalArgumentException if an invalid value is passed for {@code side}
     */
    public float getWidthInPixels(Side side) {
        return getSegmentViewDelegate(side).getWidthInPixels();
    }

    /**
     * Returns the height of a row in points.
     *
     * @return the height of the row in points
     */
    public float getRowHeightInPoints() {
        Index item = getItem();
        return switch (item.rowIndex()) {
            case ROW_INDEX_COLUMN_LABELS -> fxSheetView.getDelegate().getColumnLabelHeightInPoints();
            case ROW_INDEX_SPLIT_LINE -> fxSheetView.getDelegate().getSplitLineHeightInPoints();
            case ROW_INDEX_UNUSED -> 0.0f;
            default -> {
                Row row = item.row();
                yield row != null
                        ? row.getRowHeight()
                        : getSegmentViewDelegate(Side.LEFT).isAboveSplit() && getIndex() == 0
                          ? fxSheetView.getDelegate().getColumnLabelHeightInPoints()
                          : fxSheetView.getDelegate().getDefaultRowHeightInPoints();
            }
        };
    }

    private SegmentViewDelegate getSegmentViewDelegate(Side side) {
        return switch (side) {
            case LEFT -> fxSegmentView.getSegmentDelegateLeft();
            case RIGHT -> fxSegmentView.getSegmentDelegateRight();
            default -> throw new IllegalArgumentException("invalid value for side: " + side);
        };
    }

    @Override
    protected double computePrefHeight(double width) {
        return Math.round(getRowHeightInPixels());
    }

    @Override
    protected double computePrefWidth(double height) {
        return fxSegmentView.getSegmentDelegateLeft().getWidthInPixels() + fxSegmentView.getSegmentDelegateRight().getWidthInPixels();
    }

    @Override
    protected double computeMinHeight(double width) {
        return Math.max(1, super.computeMinHeight(width));
    }

    @Override
    public void updateIndex(int newIndex) {
        LOG.trace("updateIndex({})", newIndex);

        PlatformHelper.checkApplicationThread();

        super.updateIndex(newIndex);

        int rowIdx = newIndex;
        if (newIndex < 0) {
            // empty row
            updateItem(new Index(ROW_INDEX_UNUSED, -1, null), true);
            return;
        } else {
            if (fxSegmentView.isAboveSplit()) {
                // row is above split
                if (newIndex == 0) {
                    // row 0 is the column headers
                    updateItem(new Index(ROW_INDEX_COLUMN_LABELS, -1, null), false);
                    return;
                } else {
                    rowIdx--;
                    if (newIndex - 1 == fxSheetView.getDelegate().getSplitRow()) {
                        // row is the split line
                        updateItem(new Index(ROW_INDEX_SPLIT_LINE, -1, null), false);
                        return;
                    }
                }
            }
        }

        Row row = fxSheetView.getDelegate().getSheet().getRow(fxSegmentView.getSegmentDelegateLeft().getStartRow() + rowIdx);
        updateItem(new Index(rowIdx, row.getRowNumber(), row), false);
    }

    @Override
    protected void updateItem(Index item, boolean empty) {
        LOG.trace("updateItem({}, {})", item, empty);
        PlatformHelper.checkApplicationThread();
        super.updateItem(item, empty);
        render();
    }

    @Override
    protected Skin<?> createDefaultSkin() {
        return new Skin<>() {
            @Override
            public Skinnable getSkinnable() {
                return FxRow.this;
            }

            @Override
            public Node getNode() {
                return getGraphic();
            }

            public void dispose() {
                setGraphic(null);
            }
        };
    }

    private void render() {
        LOG.trace("render()");
        PlatformHelper.checkApplicationThread();
        try (var ignored = fxSheetView.getDelegate().readLock("FxRow.render()")) {
            if (getGraphic() instanceof FxRowGraphics fxrg) {
                fxrg.setVisible(!isEmpty());
                fxrg.update(getWidthInPixels(Side.LEFT), getWidthInPixels(Side.RIGHT), getRowHeightInPixels());
            }
        }
    }

    private void paint(Side side, Canvas canvas, Rectangle2D bounds, double widthInPixels) {
        FxSheetViewDelegate delegate = fxSheetView.getDelegate();
        try (var ignored = delegate.readLock("FxRow.paint()")) {
            Index item = getItem();
            if (item.rowIndex() == ROW_INDEX_UNUSED) {
                return;
            }
            SegmentViewDelegate segment = getSegmentViewDelegate(side);
            float xOffset = side == Side.LEFT ? delegate.getRowLabelWidthInPoints() : -delegate.getSplitXInPoints();
            float y = item.row() == null ? 0 : delegate.getRowPos(item.rowNumber());
            float sx = delegate.getScale().sx();
            float width = (float) (widthInPixels / sx);
            int firstColumn = Math.max(segment.getStartColumn(),
                    delegate.getColumnNumberFromX((float) (bounds.getMinX() / sx) - xOffset, false));
            int lastColumn = delegate.getColumnNumberFromX((float) (bounds.getMaxX() / sx) - xOffset, false);
            if (side == Side.LEFT) {
                lastColumn = Math.min(lastColumn, segment.getEndColumn() - 1);
            }

            GraphicsContext context = canvas.getGraphicsContext2D();
            context.scale(sx, delegate.getScale().sy());
            context.translate(xOffset, -y);
            try (FxCellGraphics graphics = new FxCellGraphics(canvas)) {
                switch (item.rowIndex()) {
                    case ROW_INDEX_COLUMN_LABELS -> renderColumnLabels(graphics, side, segment, firstColumn, lastColumn);
                    case ROW_INDEX_SPLIT_LINE -> renderSplitLine(graphics, -xOffset, width);
                    default -> renderRow(graphics, side, segment, item, y, width, firstColumn, lastColumn);
                }
            }
        }
    }

    private void renderRow(FxCellGraphics graphics, Side side, SegmentViewDelegate segment, Index item,
                           float y, float width, int firstColumn, int lastColumn) {
        Row row = item.row();
        assert row != null;
        SheetViewDelegate delegate = segment.getSheetViewDelegate();
        int i = item.rowNumber();
        float x = delegate.getColumnPos(segment.getStartColumn());
        float h = row.getRowHeight();

        graphics.setFill(delegate.getBackground());
        graphics.fillRect(x, y, width, h);

        graphics.setStroke(delegate.getGridColor(), delegate.get1PxHeightInPoints());
        graphics.strokeLine(x, y + h, x + width, y + h);

        graphics.setStroke(delegate.getGridColor(), delegate.get1PxWidthInPoints());
        for (int j = firstColumn; j <= lastColumn; j++) {
            float xj = delegate.getColumnPos(j);
            graphics.strokeLine(xj, y, xj, y + h);
        }

        if (side == Side.LEFT) {
            float labelWidth = delegate.getRowLabelWidthInPoints();
            delegate.drawLabel(graphics, new Rectangle2f(x - labelWidth, y, labelWidth, h), delegate.getRowName(i));
        }

        // A merged cell or overflowing text can reach the tile from another column.
        List<Cell> cells = new ArrayList<>();
        int endColumn = Math.min(segment.getEndColumn(), row.getColumnCount());
        for (int j = segment.getStartColumn(); j < endColumn; j++) {
            row.getCellIfExists(j).ifPresent(cell -> cells.add(cell.getLogicalCell()));
        }
        CellRenderer cellRenderer = new CellRenderer(delegate) {
            @Override
            protected void drawCellText(Graphics g, Rectangle2f textRect, Supplier<Rectangle2f> clip, Runnable draw) {
                graphics.drawWithTextClip(textRect, clip, draw);
            }
        };
        cellRenderer.drawCells(graphics, cells);

        if (segment.hasVLine()) {
            graphics.setFill(Color.BLACK);
            graphics.fillRect(delegate.getSplitXInPoints(), y, delegate.getSplitLineWidthInPoints(), h);
        }

        Cell cell = delegate.getCurrentLogicalCell();
        if (cell.getRowNumber() - 1 <= i && cell.getRowNumber() + cell.getVerticalSpan() >= i) {
            cellRenderer.drawSelection(graphics, cell);
        }
    }

    private void renderColumnLabels(Graphics graphics, Side side, SegmentViewDelegate segment,
                                    int firstColumn, int lastColumn) {
        SheetViewDelegate delegate = segment.getSheetViewDelegate();
        float h = delegate.getColumnLabelHeightInPoints();
        if (side == Side.LEFT) {
            float labelWidth = delegate.getRowLabelWidthInPoints();
            graphics.setFill(delegate.getLabelBackgroundColor());
            graphics.fillRect(-labelWidth, 0, labelWidth, h);
        }
        for (int j = firstColumn; j <= lastColumn; j++) {
            float x = delegate.getColumnPos(j);
            float width = delegate.getColumnPos(j + 1) - x;
            delegate.drawLabel(graphics, new Rectangle2f(x, 0, width, h), delegate.getColumnName(j));
        }

        if (segment.hasVLine()) {
            graphics.setFill(Color.BLACK);
            graphics.fillRect(delegate.getSplitXInPoints(), 0, delegate.getSplitLineWidthInPoints(), h);
        }
    }

    private void renderSplitLine(Graphics graphics, float x, float width) {
        graphics.setFill(Color.BLACK);
        graphics.fillRect(x, 0, width, getRowHeightInPoints());
    }

    private void onMousePressed(MouseEvent evt) {
        LOG.debug("onMousePressed({})", evt);

        fxSheetView.requestFocus();
        FxSheetViewDelegate svDelegate = fxSheetView.getDelegate();
        double x = evt.getX();
        int j = x < svDelegate.getRowLabelWidthInPixels() ? -1 : fxSheetView.getColumnFromXInPixels(x);
        int i = getItem().rowNumber();
        if (j < 0) {
            if (i < 0) {
                LOG.debug("onMousePressed(): left top corner clicked");
            } else {
                LOG.debug("onMousePressed(): row header clicked for row {}", i);
            }
        } else if (i < 0) {
            LOG.debug("onMousePressed(): column header clicked for column {}", j);
        } else {
            Cell cell = svDelegate.getSheet().getCell(i, j);
            svDelegate.onMousePressed(cell);
            if (evt.getButton() == javafx.scene.input.MouseButton.PRIMARY && evt.isShortcutDown()) {
                fxSheetView.openHyperlink(cell);
            }
            LOG.debug("onMousePressed(): pressed cell {}", () -> svDelegate.getCurrentLogicalCell().getCellRef());
        }
    }

    private void onMouseMoved(MouseEvent evt) {
        Index item = getItem();
        //noinspection ConstantValue - JavaFX does not guarantee that getItem() will never return null
        if (item == null || item.rowNumber() < 0 || evt.getX() < fxSheetView.getDelegate().getRowLabelWidthInPixels()) {
            fxSheetView.updateLinkCursor(this, null);
            return;
        }

        int column = fxSheetView.getColumnFromXInPixels(evt.getX());
        if (column < 0 || column >= fxSheetView.getDelegate().getColumnCount()) {
            fxSheetView.updateLinkCursor(this, null);
            return;
        }

        Cell cell = fxSheetView.getDelegate().getSheet().getCell(item.rowNumber(), column);
        fxSheetView.updateLinkCursor(this, cell);
    }
}
