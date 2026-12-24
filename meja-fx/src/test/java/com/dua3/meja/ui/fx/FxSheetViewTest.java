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
import com.dua3.utility.fx.controls.I18NInstance;
import com.dua3.utility.fx.controls.TextEditorPane;
import com.dua3.utility.math.geometry.Rectangle2f;
import com.dua3.utility.text.FontDef;
import com.dua3.utility.text.FontUtil;
import com.dua3.utility.ui.RichTextEditorModel;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.control.skin.ComboBoxListViewSkin;
import javafx.scene.image.PixelReader;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.CornerRadii;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;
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
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class FxSheetViewTest {

    @BeforeAll
    static void initJavaFx() throws Exception {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Already started
        }
        runOnFxThread(() -> Platform.setImplicitExit(false));
    }

    @Test
    void floatingToolbarButtonsReturnFocusToTheCellEditor() throws Exception {
        withFloatingEditor(fixture -> {
            var buttons = fixture.toolbar().getItems().stream()
                    .filter(ButtonBase.class::isInstance).map(ButtonBase.class::cast).toList();
            assertEquals(11, buttons.size());
            for (var button : buttons) {
                assertFalse(button.isFocusTraversable(), button.getTooltip().getText());
            }
        }, fixture -> click(toolbarButton(fixture.toolbar(), "increase.indentation")));
    }

    @Test
    void clickingAToolbarToggleReturnsFocusFromTheFontSizeField() throws Exception {
        withFloatingEditor(fixture -> {
            var sizes = toolbarComboBox(fixture.toolbar(), true);
            sizes.requestFocus();
            assertSame(sizes, sizes.getScene().getFocusOwner());
        }, fixture -> {
            click(toolbarButton(fixture.toolbar(), "bold"));
            assertTrue(fixture.editor().isBold());
        });
    }

    @Test
    void clickingADisabledToolbarButtonReturnsFocusFromTheFontSizeField() throws Exception {
        withFloatingEditor(fixture -> toolbarComboBox(fixture.toolbar(), true).requestFocus(), fixture -> {
            var undo = toolbarButton(fixture.toolbar(), "undo");
            assertTrue(undo.isDisabled());
            clickDisabledToolbarControl(undo);
        });
    }

    @Test
    void cellToolbarDisablesBackgroundColorAndKeepsTextColorEnabled() throws Exception {
        withFloatingEditor(fixture -> toolbarComboBox(fixture.toolbar(), true).requestFocus(), fixture -> {
            var background = toolbarColorPicker(fixture.toolbar(), "fill.color");
            assertTrue(background.isDisabled());
            assertFalse(toolbarColorPicker(fixture.toolbar(), "text.color").isDisabled());
            clickDisabledToolbarControl(background);
        });
    }

    @Test
    void toolbarFontSelectionReturnsFocusWhenThePopupCloses() throws Exception {
        withFloatingEditor(fixture -> toolbarComboBox(fixture.toolbar(), false).show(), fixture -> {
            var fonts = toolbarComboBox(fixture.toolbar(), false);
            assertTrue(fonts.isShowing());
            Object previousFont = fonts.getValue();
            int next = (fonts.getSelectionModel().getSelectedIndex() + 1) % fonts.getItems().size();
            fonts.getSelectionModel().select(next);
            fonts.hide();
            assertNotEquals(previousFont, fonts.getValue());
            assertEquals(fonts.getValue(), fixture.editor().getFontFamily());
        });
    }

    @Test
    void pressingEnterInTheFontDropdownReturnsFocusEvenWhenTheValueIsUnchanged() throws Exception {
        withFloatingEditor(fixture -> toolbarComboBox(fixture.toolbar(), false).show(), fixture -> {
            var fonts = toolbarComboBox(fixture.toolbar(), false);
            assertTrue(fonts.isShowing());
            var skin = assertInstanceOf(ComboBoxListViewSkin.class, fonts.getSkin());
            pressEnter(skin.getPopupContent());
            assertFalse(fonts.isShowing());
        });
    }

    @Test
    void pressingEnterInTheFontSizeFieldCommitsTheValueAndReturnsFocus() throws Exception {
        checkFontSizeField(true);
    }

    @Test
    void pressingEnterInAnEmbeddedToolbarCommitsTheFontSizeWithoutEndingCellEditing() throws Exception {
        checkFontSizeField(false);
    }

    private static void checkFontSizeField(boolean floating) throws Exception {
        withEditor(floating, fixture -> {
            var sizes = toolbarComboBox(fixture.toolbar(), true);
            sizes.requestFocus();
            sizes.getEditor().setText("23.5");
        }, fixture -> {
            pressEnter(toolbarComboBox(fixture.toolbar(), true).getEditor());
            assertEquals(23.5, fixture.editor().getFontSize());
            assertEquals("Cell text", fixture.editor().getText().toString());
        });
    }

    @Test
    void toolbarTogglesApplyAndRemoveEachStyleOnSelectedCellText() throws Exception {
        withFloatingEditor(fixture -> {
            var editor = fixture.editor();
            editor.selectRange(1, 4);
            assertAll(
                    () -> checkStyleToggle(fixture, "bold", FontDef::getBold),
                    () -> checkStyleToggle(fixture, "italic", FontDef::getItalic),
                    () -> checkStyleToggle(fixture, "underline", FontDef::getUnderline),
                    () -> checkStyleToggle(fixture, "strikethrough", FontDef::getStrikeThrough)
            );
        }, fixture -> {});
    }

    @Test
    void commitsAndRepaintsFormattingOnlyChangesWhenReopeningTheSameCell() throws Exception {
        withFloatingEditor(fixture -> {
            var view = assertInstanceOf(FxSheetView.class, fixture.editor().getScene().getRoot());
            var cell = view.getSheet().getCurrentCell();
            click(toolbarButton(fixture.toolbar(), "bold"));
            fixture.editor().setTextColor(Color.RED);
            view.stopEditing(true);
            assertEquals(Boolean.TRUE, cell.getText().runAt(0).getFontDef().getBold());
            assertTrue(hasRedText(snapshotRow(view, 0), cellBounds(view, 0, 0)), "first edit is rendered");
            view.startEditing();
        }, fixture -> {
            var view = assertInstanceOf(FxSheetView.class, fixture.editor().getScene().getRoot());
            assertTrue(fixture.editor().isBold());
            click(toolbarButton(fixture.toolbar(), "bold"));
            click(toolbarButton(fixture.toolbar(), "italic"));
            fixture.editor().setTextColor(Color.BLACK);
            view.stopEditing(true);
            var text = view.getSheet().getCurrentCell().getText();
            assertEquals("Cell text", text.toString());
            assertNotEquals(Boolean.TRUE, text.runAt(0).getFontDef().getBold());
            assertEquals(Boolean.TRUE, text.runAt(0).getFontDef().getItalic());
            assertFalse(hasRedText(snapshotRow(view, 0), cellBounds(view, 0, 0)), "second edit is rendered");
            view.startEditing();
        });
    }

    @Test
    void repaintingACellInvalidatesTheRenderedRowWithoutChangingItsGeometry() throws Exception {
        runOnFxThread(() -> {
            var sheet = GenericWorkbookFactory.instance().create().createSheet("Repaint cell");
            var cell = sheet.getCell(0, 0).set("Cell text");
            var view = new FxSheetView(sheet);
            view.resize(600, 300);
            view.layout();
            var row = findRow(view, 0);
            assertNotNull(row);
            var graphic = assertInstanceOf(Parent.class, row.getGraphic());
            graphic.layout();
            assertFalse(graphic.isNeedsLayout());

            var font = cell.getCellStyle().getFont().withColor(Color.RED);
            cell.set(RichTextEditorModel.toRichText("Cell text", font));
            view.repaintCell(cell);
            assertTrue(graphic.isNeedsLayout(), "the cached row graphic must be invalidated");
            assertTrue(hasRedText(snapshotRow(view, 0), cellBounds(view, 0, 0)));
        });
    }

    private static void click(ButtonBase button) {
        double x = button.getWidth() / 2;
        double y = button.getHeight() / 2;
        var pick = new PickResult(button, x, y);
        Event.fireEvent(button, new MouseEvent(button, button, MouseEvent.MOUSE_PRESSED, x, y, x, y,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, false, false, true, pick));
        Event.fireEvent(button, new MouseEvent(button, button, MouseEvent.MOUSE_RELEASED, x, y, x, y,
                MouseButton.PRIMARY, 1, false, false, false, false, false, false, false, false, false, true, pick));
    }

    private static void checkStyleToggle(EditorFixture fixture, String tooltipKey, Function<FontDef, @Nullable Boolean> flag) {
        var toggle = assertInstanceOf(ToggleButton.class, toolbarButton(fixture.toolbar(), tooltipKey));
        assertFalse(toggle.isSelected());
        toggle.fire();
        assertTrue(toggle.isSelected(), tooltipKey);
        var text = fixture.editor().getText();
        assertEquals(Boolean.TRUE, flag.apply(text.runAt(1).getFontDef()), tooltipKey + " was applied");
        assertNotEquals(Boolean.TRUE, flag.apply(text.runAt(0).getFontDef()));
        toggle.fire();
        assertFalse(toggle.isSelected());
        text = fixture.editor().getText();
        assertNotEquals(Boolean.TRUE, flag.apply(text.runAt(1).getFontDef()));
    }

    private static void pressEnter(Node target) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_TYPED, "\r", "", KeyCode.UNDEFINED, false, false, false, false));
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_RELEASED, "", "", KeyCode.ENTER, false, false, false, false));
    }

    private static String toolbarTooltip(String key) {
        return I18NInstance.get().get("dua3.utility.fx.controls.text.pane.tooltip." + key);
    }

    private static ButtonBase toolbarButton(ToolBar toolbar, String tooltipKey) {
        String tooltip = toolbarTooltip(tooltipKey);
        return toolbar.getItems().stream().filter(ButtonBase.class::isInstance).map(ButtonBase.class::cast)
                .filter(button -> tooltip.equals(button.getTooltip().getText()))
                .findFirst().orElseThrow(() -> new AssertionError("Missing toolbar button with tooltip " + tooltip));
    }

    private static ComboBox<?> toolbarComboBox(ToolBar toolbar, boolean editable) {
        return toolbar.getItems().stream().flatMap(FxSheetViewTest::descendants)
                .filter(ComboBox.class::isInstance).map(node -> (ComboBox<?>) node)
                .filter(combo -> combo.isEditable() == editable).findFirst().orElseThrow();
    }

    private static ColorPicker toolbarColorPicker(ToolBar toolbar, String tooltipKey) {
        String tooltip = toolbarTooltip(tooltipKey);
        return toolbar.getItems().stream().flatMap(FxSheetViewTest::descendants)
                .filter(ColorPicker.class::isInstance).map(ColorPicker.class::cast)
                .filter(picker -> tooltip.equals(picker.getAccessibleText()))
                .findFirst().orElseThrow(() -> new AssertionError("Missing toolbar color picker with accessible text " + tooltip));
    }

    private static void clickDisabledToolbarControl(Region control) {
        var container = control.getParent();
        var center = control.localToScene(control.getWidth() / 2, control.getHeight() / 2);
        // JavaFX delivers native clicks over disabled controls to their container.
        Event.fireEvent(container, new MouseEvent(MouseEvent.MOUSE_RELEASED, center.getX(), center.getY(),
                0, 0, MouseButton.PRIMARY, 1, false, false, false, false,
                false, false, false, false, false, true, new PickResult(container, center.getX(), center.getY())));
    }

    private static void withFloatingEditor(Consumer<EditorFixture> setup, Consumer<EditorFixture> action) throws Exception {
        withEditor(true, setup, action);
    }

    private static void withEditor(boolean floating, Consumer<EditorFixture> setup, Consumer<EditorFixture> action) throws Exception {
        var window = new AtomicReference<Stage>();
        var view = new AtomicReference<FxSheetView>();
        var fixture = new AtomicReference<EditorFixture>();
        try {
            runOnFxThread(() -> {
                var sheet = GenericWorkbookFactory.instance().create().createSheet("Edit cell");
                var font = FontUtil.getInstance().getDefaultFont();
                sheet.getCell(0, 0).set(RichTextEditorModel.toRichText("Cell text", font));
                view.set(new FxSheetView(sheet));
                view.get().setEditable(true);
                if (!floating) {
                    view.get().toolbarParentProperty().set(new Pane());
                }
                window.set(new Stage());
                window.get().setScene(new Scene(view.get(), 900, 340));
                window.get().show();
                view.get().startEditing();
            });
            runOnFxThread(() -> {
                var editor = assertInstanceOf(TextEditorPane.class, view.get().lookup(".text-editor-pane"));
                var toolbar = Window.getWindows().stream().filter(w -> (w != window.get()) == floating && w.isShowing())
                        .map(w -> w.getScene().lookup(".tool-bar")).filter(ToolBar.class::isInstance)
                        .map(ToolBar.class::cast).findFirst().orElseThrow();
                fixture.set(new EditorFixture(editor, toolbar));
            });
            runOnFxThread(() -> {
                view.get().requestFocus();
                assertSame(view.get(), window.get().getScene().getFocusOwner());
                setup.accept(fixture.get());
            });
            runOnFxThread(() -> action.accept(fixture.get()));
            runOnFxThread(() -> {
                assertSame(fixture.get().editor(), window.get().getScene().getFocusOwner());
                if (floating) {
                    var toolbar = fixture.get().toolbar();
                    assertNotSame(toolbarComboBox(toolbar, true), toolbar.getScene().getFocusOwner());
                }
                assertTrue(view.get().getDelegate().isEditing());
            });
        } finally {
            runOnFxThread(() -> {
                if (view.get() != null) {
                    view.get().stopEditing(false);
                }
                if (window.get() != null) {
                    window.get().close();
                }
            });
        }
    }

    private record EditorFixture(TextEditorPane editor, ToolBar toolbar) {}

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

    @Test
    @Order(2)
    void wideScrollbarThumbUsesRectangularBackgrounds() throws Exception {
        runOnFxThread(() -> {
            GenericWorkbook wb = GenericWorkbookFactory.instance().create();
            FxSheetView view = new FxSheetView(wb.createSheet("Wide scrollbar"));
            var bar = view.getHScrollbar();
            bar.setMax(100);
            bar.setVisibleAmount(100);
            new Scene(new Pane(bar));
            bar.applyCss();
            bar.resize(4600, 16);
            bar.layout();

            Region thumb = assertInstanceOf(Region.class, bar.lookup(".thumb"));
            assertTrue(thumb.getWidth() > 4096);
            var background = thumb.getBackground();
            assertNotNull(background);
            assertFalse(background.getFills().isEmpty());
            for (var fill : background.getFills()) {
                assertEquals(CornerRadii.EMPTY, fill.getRadii());
            }
        });
    }

    @Test
    @Order(2)
    void wideSheetKeepsRowTexturesWithinBudgetAfterResizeAndScroll() throws Exception {
        runOnFxThread(() -> {
            GenericWorkbook wb = GenericWorkbookFactory.instance().create();
            GenericSheet sheet = wb.createSheet("Wide backgrounds");
            sheet.setColumnWidth(0, 80);
            sheet.setColumnWidth(1, 5000);
            sheet.setColumnWidth(2, 6000);
            sheet.splitAt(0, 1);
            var frozen = wb.getCellStyle("Frozen");
            frozen.setFillPattern(FillPattern.SOLID);
            frozen.setFillFgColor(Color.RED);
            var first = wb.getCellStyle("First scrollable");
            first.setFillPattern(FillPattern.SOLID);
            first.setFillFgColor(Color.GREEN);
            var last = wb.getCellStyle("Last scrollable");
            last.setFillPattern(FillPattern.SOLID);
            last.setFillFgColor(Color.BLUE);
            sheet.getCell(0, 0).set("Frozen").setCellStyle(frozen);
            sheet.getCell(0, 1).setCellStyle(first);
            sheet.getCell(0, 2).setCellStyle(last);

            FxSheetView view = new FxSheetView(sheet);
            view.resize(800, 240);
            view.layout();
            assertRowTextureSizes(view);

            view.resize(4600, 240);
            view.layout();
            assertRowTextureSizes(view);
            int split = (int) Math.ceil(view.getDelegate().getSplitXInPixels());
            assertRowPixel(view, split - 10, 0xFFFF0000);
            assertRowPixel(view, split + 10, 0xFF008000);
            assertRowPixel(view, 4200, 0xFF008000);

            view.getHScrollbar().setValue(5100);
            view.layout();
            assertRowTextureSizes(view);
            assertRowPixel(view, split - 10, 0xFFFF0000);
            assertRowPixel(view, split + 10, 0xFF0000FF);
            assertRowPixel(view, 4200, 0xFF0000FF);
        });
    }

    @Test
    @Order(2)
    void narrowSheetKeepsTheGridBeyondItsColumnsOutOfRowTextures() throws Exception {
        runOnFxThread(() -> {
            GenericWorkbook wb = GenericWorkbookFactory.instance().create();
            GenericSheet sheet = wb.createSheet("Narrow sheet");
            sheet.setColumnWidth(0, 180);
            var style = wb.getCellStyle("Filled");
            style.setFillPattern(FillPattern.SOLID);
            style.setFillFgColor(Color.RED);
            sheet.getCell(0, 0).set("Example").setCellStyle(style);

            FxSheetView view = new FxSheetView(sheet);
            view.resize(4600, 240);
            view.layout();
            FxRow row = findRow(view, 0);
            assertNotNull(row);
            Parent graphic = (Parent) row.getGraphic();
            graphic.layout();

            var delegate = view.getDelegate();
            double sheetEnd = delegate.getRowLabelWidthInPixels()
                    + delegate.getColumnPos(delegate.getColumnCount()) * delegate.getScale().sx();
            double canvasWidth = descendants(graphic).filter(Canvas.class::isInstance).map(Canvas.class::cast)
                    .mapToDouble(Canvas::getWidth).sum();
            assertTrue(canvasWidth > 0 && canvasWidth <= sheetEnd + 1,
                    () -> "row canvases span " + canvasWidth + " pixels for a " + sheetEnd + " pixel sheet");
            assertRowPixel(view, (int) sheetEnd - 10, 0xFFFF0000);

            double columnWidth = delegate.getDefaultColumnWidthInPixels();
            double boundary = sheetEnd + 20 * columnWidth;
            assertRowPixel(view, (int) (boundary + columnWidth / 2), 0xFFFFFFFF);
            var params = new SnapshotParameters();
            params.setViewport(new Rectangle2D(Math.floor(boundary) - 1, Math.floor(row.getRowHeightInPixels() / 2), 4, 1));
            var pixels = graphic.snapshot(params, null).getPixelReader();
            assertTrue(IntStream.range(0, 4).anyMatch(x -> pixels.getColor(x, 0).getRed() < 0.95),
                    "expected a vertical grid line beyond the sheet's columns");
        });
    }

    private static void assertRowTextureSizes(FxSheetView view) {
        double outputScale = Math.ceil(Screen.getScreens().stream()
                .mapToDouble(screen -> Math.max(screen.getOutputScaleX(), screen.getOutputScaleY()))
                .max().orElse(1.0));
        var canvases = descendants(view).filter(FxRow.class::isInstance).map(FxRow.class::cast)
                .flatMap(row -> {
                    Parent graphic = (Parent) row.getGraphic();
                    graphic.layout();
                    return descendants(graphic);
                })
                .filter(Canvas.class::isInstance).map(Canvas.class::cast).toList();
        assertFalse(canvases.isEmpty());
        for (Canvas canvas : canvases) {
            assertTrue(canvas.getWidth() * outputScale <= 4096, () -> "oversized row canvas width: " + canvas.getWidth());
            assertTrue(canvas.getHeight() * outputScale <= 4096, () -> "oversized row canvas height: " + canvas.getHeight());
        }
    }

    private static Stream<Node> descendants(Node node) {
        return node instanceof Parent parent
                ? Stream.concat(Stream.of(node), parent.getChildrenUnmodifiable().stream().flatMap(FxSheetViewTest::descendants))
                : Stream.of(node);
    }

    private static void assertRowPixel(FxSheetView view, int x, int color) {
        FxRow row = findRow(view, 0);
        assertNotNull(row);
        var params = new SnapshotParameters();
        params.setViewport(new Rectangle2D(x, Math.floor(row.getRowHeightInPixels() / 2), 1, 1));
        assertEquals(color, row.getGraphic().snapshot(params, null).getPixelReader().getArgb(0, 0),
                () -> "row fill at x=" + x + ", horizontal scroll=" + view.getHScrollbar().getValue());
    }

    private static void checkTextOverflowOnFxThread(HAlign alignment, int source, int adjacent, int twoAway, int threeAway) throws Exception {
        runOnFxThread(() -> checkTextOverflow(alignment, source, adjacent, twoAway, threeAway));
    }

    private static void runOnFxThread(Runnable action) throws Exception {
        var task = new FutureTask<Void>(action, null);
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
    void rapidDownMovesBringTheSelectedRowIntoViewAtTheBottom() throws Exception {
        var createView = new FutureTask<>(() -> {
            GenericWorkbook wb = GenericWorkbookFactory.instance().create();
            GenericSheet sheet = wb.createSheet("Repeated navigation");
            sheet.getCell(119, 0).set("Last row");
            sheet.splitAt(1, 0);
            for (int i = 1; i < 40; i++) {
                sheet.setRowHeight(i, 15 + i % 4 * 4);
            }

            FxSheetView view = new FxSheetView(sheet);
            var flow = scrollableFlow(view);
            var cellFactory = flow.getCellFactory();
            flow.setCellFactory(f -> {
                FxRow row = cellFactory.call(f);
                // Without scene CSS, the rows need their skin installed explicitly.
                row.setSkin(row.createDefaultSkin());
                return row;
            });
            view.resize(800, 280);
            view.layout();
            return view;
        });
        Platform.runLater(createView);
        FxSheetView view = createView.get(10, TimeUnit.SECONDS);

        runOnFxThread(() -> {
            view.layout();
            var flow = scrollableFlow(view);
            FxRow last = flow.getLastVisibleCell();
            assertNotNull(last);
            int start = last.getItem().rowNumber() - 1;
            assertTrue(view.setCurrentCell(start, 0));

            // Deliver the selection moves in one FX event, before any queued scroll can run.
            for (int i = 0; i < 5; i++) {
                view.move(Direction.SOUTH);
            }
            assertEquals(start + 5, view.getSheet().getCurrentCell().getRowNumber());
            view.scrollToCurrentCell();
        });

        runOnFxThread(() -> {
            view.layout();
            var flow = scrollableFlow(view);
            int index = view.getSheet().getCurrentCell().getRowNumber() - view.getDelegate().getSplitRow();
            FxRow selected = flow.getVisibleCell(index);
            assertNotNull(selected, "the selected row must be visible after the burst of moves");
            assertEquals(flow.getHeight(), selected.getLayoutY() + selected.getHeight(), 1.0,
                    "the selected row must be aligned to the bottom of the viewport");
        });
    }

    private static VirtualFlowWithHiddenScrollBars<FxRow> scrollableFlow(FxSheetView view) {
        return descendants(view).filter(FxSegmentView.class::isInstance).map(FxSegmentView.class::cast)
                .filter(segment -> !segment.isAboveSplit()).findFirst().orElseThrow().getFlow();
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
