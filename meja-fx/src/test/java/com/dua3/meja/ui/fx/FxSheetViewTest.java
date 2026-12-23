package com.dua3.meja.ui.fx;

import com.dua3.meja.model.Direction;
import com.dua3.meja.model.FillPattern;
import com.dua3.meja.model.HAlign;
import com.dua3.meja.model.VAlign;
import com.dua3.meja.model.generic.GenericSheet;
import com.dua3.meja.model.generic.GenericWorkbook;
import com.dua3.meja.model.generic.GenericWorkbookFactory;
import com.dua3.utility.data.Color;
import com.dua3.utility.fx.PlatformHelper;
import com.dua3.utility.math.geometry.Rectangle2f;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.image.PixelReader;
import javafx.scene.layout.Pane;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FxSheetViewTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Already started
        }
    }

    @Test
    @Order(2)
    void leftAlignedTextDoesNotCrossOccupiedCells() throws Exception {
        checkTextOverflowOnFxThread(HAlign.ALIGN_LEFT, 0, 1, 2, 3);
    }

    @Test
    @Order(2)
    void rightAlignedTextDoesNotCrossOccupiedCells() throws Exception {
        checkTextOverflowOnFxThread(HAlign.ALIGN_RIGHT, 3, 2, 1, 0);
    }

    private static void checkTextOverflowOnFxThread(HAlign alignment, int source, int adjacent, int twoAway, int threeAway) throws Exception {
        var task = new FutureTask<Void>(() -> checkTextOverflow(alignment, source, adjacent, twoAway, threeAway), null);
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    private static void checkTextOverflow(HAlign alignment, int source, int adjacent, int twoAway, int threeAway) {
        GenericWorkbook wb = GenericWorkbookFactory.instance().create();
        GenericSheet sheet = wb.createSheet("Overflow");
        for (int col = 0; col < 4; col++) {
            sheet.setColumnWidth(col, 32);
        }
        sheet.setRowHeight(0, 28);
        sheet.setRowHeight(1, 28);
        sheet.setRowHeight(2, 28);
        sheet.setRowHeight(3, 28);
        sheet.getCell(0, twoAway).set("X");
        sheet.getCell(2, adjacent).set("X");
        sheet.getCell(2, threeAway).set("X");

        var style = wb.getCellStyle("Overflow");
        style.setHAlign(alignment);
        style.setWrap(false);
        style.setFont(style.getFont().withColor(Color.RED));
        sheet.getCell(0, source).set("W".repeat(30)).setCellStyle(style);
        sheet.getCell(1, source).set("W".repeat(30)).setCellStyle(style);
        sheet.getCell(2, source).set("W".repeat(30)).setCellStyle(style);

        var fill = wb.getCellStyle("Fill");
        fill.setFillPattern(FillPattern.SOLID);
        fill.setFillFgColor(Color.WHITE);
        sheet.getCell(1, adjacent).setCellStyle(fill);

        var wrappedStyle = wb.getCellStyle("Distributed vertical alignment");
        wrappedStyle.setHAlign(alignment);
        wrappedStyle.setWrap(false);
        wrappedStyle.setVAlign(VAlign.ALIGN_DISTRIBUTED);
        wrappedStyle.setFont(style.getFont());
        sheet.getCell(3, source).set("W".repeat(30)).setCellStyle(wrappedStyle);
        sheet.getCell(3, adjacent).set("X").setCellStyle(fill);
        sheet.getCell(3, threeAway).set("X").setCellStyle(fill);

        FxSheetView view = new FxSheetView(sheet);
        view.resize(600, 300);
        view.layout();
        PixelReader blocked = snapshotRow(view, 0);
        PixelReader unblocked = snapshotRow(view, 1);
        PixelReader gap = snapshotRow(view, 2);
        PixelReader distributed = snapshotRow(view, 3);

        assertTrue(hasRedText(blocked, cellBounds(view, 0, source)), "text in its own cell");
        assertTrue(hasRedText(blocked, cellBounds(view, 0, adjacent)), "text overflowing into an empty cell");
        assertFalse(hasRedText(blocked, cellBounds(view, 0, twoAway)), "text inside an occupied cell");
        assertFalse(hasRedText(blocked, cellBounds(view, 0, threeAway)), "text beyond the occupied cell");
        assertTrue(hasRedText(unblocked, cellBounds(view, 1, adjacent)), "text over an empty cell's fill");
        assertTrue(hasRedText(unblocked, cellBounds(view, 1, threeAway)), "text reaching the edge column through empty cells");
        assertTrue(hasRedText(gap, cellBounds(view, 2, source)), "text next to an occupied cell");
        assertFalse(hasRedText(gap, cellBounds(view, 2, adjacent)), "text over the first occupied cell");
        assertFalse(hasRedText(gap, cellBounds(view, 2, twoAway)), "text in the gap between occupied cells");
        assertFalse(hasRedText(gap, cellBounds(view, 2, threeAway)), "text over the second occupied cell");
        assertTrue(hasRedText(distributed, cellBounds(view, 3, source)), "vertically distributed text in its own cell");
        assertFalse(hasRedText(distributed, cellBounds(view, 3, twoAway)), "vertically distributed text in the gap between occupied cells");

        var farBlocker = sheet.getCell(1, threeAway).set("X");
        var nearBlocker = sheet.getCell(1, adjacent).set("X");
        view.repaintCell(farBlocker);
        view.repaintCell(nearBlocker);
        view.layout();
        PixelReader updated = snapshotRow(view, 1);
        assertFalse(hasRedText(updated, cellBounds(view, 1, twoAway)), "repaint clears overflow from the gap between occupied cells");
    }

    private static PixelReader snapshotRow(FxSheetView view, int rowNumber) {
        FxRow row = findRow(view, rowNumber);
        assertNotNull(row, "the row containing the text must be rendered");
        return row.getGraphic().snapshot(null, null).getPixelReader();
    }

    private static Rectangle2f cellBounds(FxSheetView view, int row, int column) {
        var delegate = view.getDelegate();
        float left = delegate.getRowLabelWidthInPixels() + delegate.getScale().sx() * delegate.getColumnPos(column);
        float right = delegate.getRowLabelWidthInPixels() + delegate.getScale().sx() * delegate.getColumnPos(column + 1);
        return Rectangle2f.of(left, 0, right - left, delegate.getRowHeightInPixels(row));
    }

    private static boolean hasRedText(PixelReader pixels, Rectangle2f bounds) {
        for (int y = (int) Math.ceil(bounds.yMin()) + 1; y < (int) bounds.yMax() - 1; y++) {
            for (int x = (int) Math.ceil(bounds.xMin()) + 1; x < (int) bounds.xMax() - 1; x++) {
                var color = pixels.getColor(x, y);
                if (color.getRed() > color.getGreen() + 0.25 && color.getRed() > color.getBlue() + 0.25) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    @Order(3)
    void testFxSheetViewLifecycle() {
        PlatformHelper.runAndWait(() -> {
            GenericWorkbook wb = GenericWorkbookFactory.instance().create();
            GenericSheet sheet = wb.createSheet("FxTestSheet");
            sheet.getCell(0, 0).set("Start");
            sheet.getCell(5, 5).set("End");

            FxSheetView view = new FxSheetView(sheet);

            assertSame(sheet, view.getSheet());
            assertNotNull(view.getDelegate());
            assertNotNull(view.getObservableSheet());
            assertNotNull(view.getDisplayScale());
            assertNotNull(view.getLocale());
            assertNotNull(view.sheetScaleXProperty());
            assertNotNull(view.sheetScaleYProperty());

            // Editable
            view.setEditable(true);
            assertTrue(view.isEditable());
            assertTrue(view.editableProperty().get());
            view.setEditable(false);
            assertFalse(view.isEditable());

            // Allow open links
            view.setAllowOpenLinks(true);
            assertTrue(view.getAllowOpenLinks());
            view.setAllowOpenLinks(false);
            assertFalse(view.getAllowOpenLinks());

            // Toolbar parent
            Pane toolbarPane = new Pane();
            view.toolbarParentProperty().set(toolbarPane);
            assertSame(toolbarPane, view.toolbarParentProperty().get());

            // Navigation
            assertTrue(view.setCurrentCell(2, 3));
            assertEquals(2, sheet.getCurrentCell().getRowNumber());
            assertEquals(3, sheet.getCurrentCell().getColumnNumber());

            view.moveHome();
            assertEquals(0, sheet.getCurrentCell().getRowNumber());
            assertEquals(0, sheet.getCurrentCell().getColumnNumber());

            view.moveEnd();
            assertEquals(5, sheet.getCurrentCell().getRowNumber());
            assertEquals(5, sheet.getCurrentCell().getColumnNumber());

            view.move(Direction.NORTH);
            assertEquals(4, sheet.getCurrentCell().getRowNumber());

            view.movePage(Direction.SOUTH);

            // Repaint, focus, scroll
            assertDoesNotThrow(() -> view.repaintCell(sheet.getCell(0, 0)));
            assertDoesNotThrow(view::scrollToCurrentCell);
            assertDoesNotThrow(view::focusView);
            assertDoesNotThrow(view::copyToClipboard);
            assertDoesNotThrow(view::updateContent);
        });
    }

    @Test
    @Order(1)
    void cellBoundsTrackRenderedRowAfterScrollingToHighRow() throws InterruptedException {
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Platform.runLater(() -> {
            try {
                GenericWorkbook wb = GenericWorkbookFactory.instance().create();
                GenericSheet sheet = wb.createSheet("FxHighRowTest");
                sheet.getCell(700, 0).set("editable");

                FxSheetView view = new FxSheetView(sheet);
                view.resize(800, 600);
                view.layout();
                view.setCurrentCell(700, 0);
                view.scrollToCurrentCell();

                Platform.runLater(() -> Platform.runLater(() -> {
                    try {
                        view.layout();
                        FxRow row = findRow(view, 700);
                        assertNotNull(row, "the edited row must be rendered after scrolling");
                        Bounds rowBounds = view.sceneToLocal(row.localToScene(row.getBoundsInLocal()));
                        Rectangle2f cellBounds = view.getCellRectInLocal(sheet.getCell(700, 0));
                        assertEquals(rowBounds.getMinY(), cellBounds.y(), 1.0);
                    } catch (Throwable t) {
                        failure.set(t);
                    } finally {
                        finished.countDown();
                    }
                }));
            } catch (Throwable t) {
                failure.set(t);
                finished.countDown();
            }
        });

        assertTrue(finished.await(10, TimeUnit.SECONDS), "JavaFX test did not complete");
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
    }

    private static @Nullable FxRow findRow(Node node, int rowNumber) {
        if (node instanceof FxRow row && row.getItem().rowNumber() == rowNumber) {
            return row;
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                FxRow row = findRow(child, rowNumber);
                if (row != null) {
                    return row;
                }
            }
        }
        return null;
    }

}
