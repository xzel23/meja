package com.dua3.meja.ui.swing;

import com.dua3.meja.model.CellType;
import com.dua3.meja.model.Direction;
import com.dua3.meja.model.FillPattern;
import com.dua3.meja.model.HAlign;
import com.dua3.meja.model.VAlign;
import com.dua3.meja.model.generic.GenericSheet;
import com.dua3.meja.model.generic.GenericWorkbook;
import com.dua3.meja.model.generic.GenericWorkbookFactory;
import com.dua3.meja.ui.SheetView;
import com.dua3.utility.data.Color;
import com.dua3.utility.math.geometry.Rectangle2f;
import com.dua3.utility.text.FontDef;
import com.dua3.utility.text.FontUtil;
import com.dua3.utility.ui.RichTextEditorModel;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.JToolBar;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class SwingSheetViewTest {

    @Test
    void leftAlignedTextDoesNotCrossOccupiedCells() throws Exception {
        SwingUtilities.invokeAndWait(() -> checkTextOverflow(HAlign.ALIGN_LEFT, 0, 1, 2, 3));
    }

    @Test
    void rightAlignedTextDoesNotCrossOccupiedCells() throws Exception {
        SwingUtilities.invokeAndWait(() -> checkTextOverflow(HAlign.ALIGN_RIGHT, 3, 2, 1, 0));
    }

    @Test
    void cellToolbarDisablesBackgroundColorAndKeepsTextColorEnabled() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var sheet = GenericWorkbookFactory.instance().create().createSheet("Edit cell");
            sheet.getCell(0, 0).set("Cell text");
            var toolbarParent = new JPanel();
            var view = new SwingSheetView(sheet);
            view.setToolbarParent(toolbarParent);
            view.setEditable(true);
            try {
                view.startEditing();
                var toolbar = assertInstanceOf(JToolBar.class, toolbarParent.getComponent(0));
                var colors = Arrays.stream(toolbar.getComponents()).filter(JComboBox.class::isInstance)
                        .map(c -> (JComboBox<?>) c).filter(combo -> combo.getItemAt(0) instanceof Color).toList();
                var background = colors.stream().filter(combo -> Color.TRANSPARENT_WHITE.equals(combo.getItemAt(0)))
                        .findFirst().orElseThrow();
                var text = colors.stream().filter(combo -> Color.BLACK.equals(combo.getItemAt(0)))
                        .findFirst().orElseThrow();
                assertFalse(background.isEnabled());
                assertTrue(text.isEnabled());
            } finally {
                view.stopEditing(false);
            }
        });
    }

    @Test
    void toolbarButtonsDoNotTakeFocusAndToggleFormattingOnCellText() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var sheet = GenericWorkbookFactory.instance().create().createSheet("Edit cell");
            var cell = sheet.getCell(0, 0);
            cell.set(RichTextEditorModel.toRichText("Cell text", FontUtil.getInstance().getDefaultFont()));
            var toolbarParent = new JPanel();
            var view = new SwingSheetView(sheet);
            view.setToolbarParent(toolbarParent);
            view.setEditable(true);
            try {
                view.startEditing();
                var toolbar = assertInstanceOf(JToolBar.class, toolbarParent.getComponent(0));
                var buttons = Arrays.stream(toolbar.getComponents()).filter(AbstractButton.class::isInstance)
                        .map(AbstractButton.class::cast).toList();
                assertEquals(11, buttons.size());
                for (var button : buttons) {
                    assertFalse(button.isFocusable(), button.getText());
                    assertFalse(button.isRequestFocusEnabled(), button.getText());
                }
                assertAll(
                        () -> checkStyleToggle(view, toolbar, "B", FontDef::getBold),
                        () -> checkStyleToggle(view, toolbar, "I", FontDef::getItalic),
                        () -> checkStyleToggle(view, toolbar, "U", FontDef::getUnderline),
                        () -> checkStyleToggle(view, toolbar, "S", FontDef::getStrikeThrough)
                );
            } finally {
                view.stopEditing(false);
            }
        });
    }

    @Test
    void toolbarRecognizesAndClearsFormattingInheritedFromTheSelectedTextFont() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var sheet = GenericWorkbookFactory.instance().create().createSheet("Edit styled cell");
            var cell = sheet.getCell(0, 0);
            var font = FontUtil.getInstance().getDefaultFont()
                    .withBold(true).withItalic(true).withUnderline(true).withStrikeThrough(true);
            cell.set(RichTextEditorModel.toRichText("Styled cell text", font));
            var toolbarParent = new JPanel();
            var view = new SwingSheetView(sheet);
            view.setToolbarParent(toolbarParent);
            view.setEditable(true);
            view.startEditing();
            try {
                var toolbar = assertInstanceOf(JToolBar.class, toolbarParent.getComponent(0));
                var toggles = Arrays.stream(toolbar.getComponents()).filter(JToggleButton.class::isInstance)
                        .map(JToggleButton.class::cast).toList();
                assertEquals(4, toggles.size());
                for (var toggle : toggles) {
                    assertTrue(toggle.isSelected(), toggle.getText());
                    toggle.doClick(0);
                }
                view.stopEditing(true);
                var result = cell.getText().runAt(0).getFontDef();
                assertNotEquals(Boolean.TRUE, result.getBold());
                assertNotEquals(Boolean.TRUE, result.getItalic());
                assertNotEquals(Boolean.TRUE, result.getUnderline());
                assertNotEquals(Boolean.TRUE, result.getStrikeThrough());
            } finally {
                view.stopEditing(false);
            }
        });
    }

    @Test
    void toolbarFontSizeComboCanTakeKeyboardInputAndApplyTheSelection() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var sheet = GenericWorkbookFactory.instance().create().createSheet("Change cell font size");
            var cell = sheet.getCell(0, 0);
            cell.set("Cell text");
            var toolbarParent = new JPanel();
            var view = new SwingSheetView(sheet);
            view.setToolbarParent(toolbarParent);
            view.setEditable(true);
            view.startEditing();
            try {
                var toolbar = assertInstanceOf(JToolBar.class, toolbarParent.getComponent(0));
                var sizes = Arrays.stream(toolbar.getComponents()).filter(JComboBox.class::isInstance)
                        .map(c -> (JComboBox<?>) c).filter(combo -> combo.getItemAt(0) instanceof Float)
                        .findFirst().orElseThrow();
                assertTrue(sizes.isFocusable());
                sizes.setSelectedItem(24.0f);
                assertTrue(view.getDelegate().isEditing());
                view.stopEditing(true);
                assertEquals(24.0f, cell.getText().runAt(0).getFontDef().getSize().floatValue());
            } finally {
                view.stopEditing(false);
            }
        });
    }

    private static void checkStyleToggle(SwingSheetView view, JToolBar toolbar, String label,
                                         Function<FontDef, @Nullable Boolean> flag) {
        if (!view.getDelegate().isEditing()) {
            view.startEditing();
        }
        var button = Arrays.stream(toolbar.getComponents()).filter(AbstractButton.class::isInstance)
                .map(AbstractButton.class::cast).filter(b -> label.equals(b.getText())).findFirst().orElseThrow();
        assertFalse(button.isSelected());
        button.doClick(0);
        view.stopEditing(true);
        var cell = view.getSheet().getCurrentCell();
        assertEquals(Boolean.TRUE, flag.apply(cell.getText().iterator().next().getFontDef()), label + " was applied");
        view.startEditing();
        assertTrue(button.isSelected(), label + " is selected after reopening the cell");
        button.doClick(0);
        view.stopEditing(true);
        assertNotEquals(Boolean.TRUE, flag.apply(cell.getText().iterator().next().getFontDef()));
    }

    @Test
    void deleteAndBackspaceClearTheSelectedCellOnlyWhenEditable() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var workbook = GenericWorkbookFactory.instance().create();
            var sheet = workbook.createSheet("Clear cell");
            sheet.getCell(0, 0).set("Other cell");
            var selected = sheet.getCell(1, 1);
            SwingSheetView view = new SwingSheetView(sheet);
            assertTrue(view.setCurrentCell(1, 1));

            for (int keyCode : new int[]{KeyEvent.VK_DELETE, KeyEvent.VK_BACK_SPACE}) {
                selected.set("Selected cell");
                KeyStroke keyStroke = KeyStroke.getKeyStroke(keyCode, 0);
                Object binding = view.getInputMap(JComponent.WHEN_FOCUSED).get(keyStroke);
                var action = view.getActionMap().get(binding);
                assertNotNull(action);
                var event = new ActionEvent(view, ActionEvent.ACTION_PERFORMED, null);

                view.setEditable(false);
                action.actionPerformed(event);
                assertEquals(CellType.TEXT, selected.getCellType());

                view.setEditable(true);
                action.actionPerformed(event);
                assertEquals(CellType.BLANK, selected.getCellType());
                assertEquals(CellType.TEXT, sheet.getCell(0, 0).getCellType());
                assertEquals(selected, sheet.getCurrentCell());
                assertFalse(view.getDelegate().isEditing());
            }
        });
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

        SwingSheetView view = new SwingSheetView(sheet);
        view.updateContent();
        SwingSegmentView segment = new SwingSegmentView(view.getDelegate(), SheetView.Quadrant.BOTTOM_RIGHT);
        segment.getSvDelegate().updateLayout();
        BufferedImage image = new BufferedImage(segment.getWidth(), segment.getHeight(), BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            segment.paint(graphics);
        } finally {
            graphics.dispose();
        }

        assertTrue(hasRedText(image, cellBounds(sheet, segment, 0, source)), "text in its own cell");
        assertTrue(hasRedText(image, cellBounds(sheet, segment, 0, adjacent)), "text overflowing into an empty cell");
        assertFalse(hasRedText(image, cellBounds(sheet, segment, 0, twoAway)), "text inside an occupied cell");
        assertFalse(hasRedText(image, cellBounds(sheet, segment, 0, threeAway)), "text beyond the occupied cell");
        assertTrue(hasRedText(image, cellBounds(sheet, segment, 1, adjacent)), "text over an empty cell's fill");
        assertTrue(hasRedText(image, cellBounds(sheet, segment, 1, threeAway)), "text reaching the edge column through empty cells");
        assertTrue(hasRedText(image, cellBounds(sheet, segment, 2, source)), "text next to an occupied cell");
        assertFalse(hasRedText(image, cellBounds(sheet, segment, 2, adjacent)), "text over the first occupied cell");
        assertFalse(hasRedText(image, cellBounds(sheet, segment, 2, twoAway)), "text in the gap between occupied cells");
        assertFalse(hasRedText(image, cellBounds(sheet, segment, 2, threeAway)), "text over the second occupied cell");
        assertTrue(hasRedText(image, cellBounds(sheet, segment, 3, source)), "vertically distributed text in its own cell");
        assertFalse(hasRedText(image, cellBounds(sheet, segment, 3, twoAway)), "vertically distributed text in the gap between occupied cells");
    }

    private static Rectangle2f cellBounds(GenericSheet sheet, SwingSegmentView segment, int row, int column) {
        var delegate = segment.getSvDelegate();
        var rect = delegate.getSheetViewDelegate().getCellRect(sheet.getCell(row, column));
        var transform = delegate.getTransformation();
        return Rectangle2f.withCorners(transform.transform(rect.min()), transform.transform(rect.max()));
    }

    private static boolean hasRedText(BufferedImage image, Rectangle2f bounds) {
        for (int y = (int) Math.ceil(bounds.yMin()) + 1; y < (int) bounds.yMax() - 1; y++) {
            for (int x = (int) Math.ceil(bounds.xMin()) + 1; x < (int) bounds.xMax() - 1; x++) {
                int rgb = image.getRGB(x, y);
                int red = rgb >> 16 & 0xff;
                int green = rgb >> 8 & 0xff;
                int blue = rgb & 0xff;
                if (red > green + 60 && red > blue + 60) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void testSwingSheetViewBasic() {
        GenericWorkbook wb = GenericWorkbookFactory.instance().create();
        GenericSheet sheet = wb.createSheet("TestSheet");
        sheet.getCell(0, 0).set("Start");
        sheet.getCell(5, 5).set("End");

        SwingSheetView view = new SwingSheetView(sheet);

        assertSame(sheet, view.getSheet());
        assertNotNull(view.getDelegate());
        assertNotNull(view.getLocale());
        assertNotNull(view.getDisplayScale());

        // Editable
        view.setEditable(false);
        assertFalse(view.isEditable());
        view.setEditable(true);
        assertTrue(view.isEditable());

        // Allow open links
        view.setAllowOpenLinks(true);
        assertTrue(view.getAllowOpenLinks());
        view.setAllowOpenLinks(false);
        assertFalse(view.getAllowOpenLinks());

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

        // Repaint and update
        assertDoesNotThrow(() -> view.repaintCell(sheet.getCell(0, 0)));
        assertDoesNotThrow(view::updateContent);
        assertDoesNotThrow(view::focusView);
        assertDoesNotThrow(view::scrollToCurrentCell);
        assertDoesNotThrow(view::copyToClipboard);

        // Editing lifecycle
        view.startEditing();
        view.stopEditing(false);
        view.startEditing();
        view.stopEditing(true);
    }
}
