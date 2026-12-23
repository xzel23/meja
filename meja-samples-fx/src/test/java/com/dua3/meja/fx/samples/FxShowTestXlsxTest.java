package com.dua3.meja.fx.samples;

import com.dua3.meja.model.Cell;
import com.dua3.meja.model.CellType;
import com.dua3.meja.ui.fx.FxSheetView;
import com.dua3.meja.ui.fx.FxWorkbookView;
import com.dua3.utility.fx.PlatformHelper;
import com.dua3.utility.fx.controls.TextEditorPane;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToolBar;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class FxShowTestXlsxTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException ignored) {
            PlatformHelper.runAndWait(() -> Platform.setImplicitExit(false));
        }
    }

    @Test
    void commitsSuccessiveFormattingEditsInTheDisplayedWorkbook() throws Exception {
        var stage = onFxThread(() -> {
            var sample = new FxShowTestXlsx();
            var window = new Stage();
            sample.start(window);
            return window;
        });
        var workbookView = (FxWorkbookView) stage.getScene().getRoot();
        try (var workbook = workbookView.getWorkbook().orElseThrow()) {
            var view = workbookView.getCurrentView().orElseThrow();
            var cell = view.getSheet().getCell(1, 1).getLogicalCell();
            try {
                checkRepeatedFormatting(view, cell, cell.getText().toString());
                runOnFxThread(() -> cell.set("00123"));
                checkRepeatedFormatting(view, cell, "00123");
            } finally {
                PlatformHelper.runAndWait(() -> {
                    view.stopEditing(false);
                    stage.close();
                });
            }
        }
    }

    private static void checkRepeatedFormatting(FxSheetView view, Cell cell, String text) throws Exception {
        editWithToolbar(view, cell, "Bold");
        editWithToolbar(view, cell, "Italic");
        assertEquals(text, cell.getText().toString());
        var font = cell.getText().runAt(0).getFontDef();
        assertEquals(Boolean.TRUE, font.getBold());
        assertEquals(Boolean.TRUE, font.getItalic());
    }

    private static void editWithToolbar(FxSheetView view, Cell cell, String buttonLabel) throws Exception {
        runOnFxThread(() -> {
            view.setCurrentCell(cell.getRowNumber(), cell.getColumnNumber());
            view.startEditing();
        });
        runOnFxThread(() -> {
            view.applyCss();
            var window = view.getScene().getWindow();
            var toolbar = Window.getWindows().stream()
                    .filter(w -> w instanceof Stage stage && stage.getOwner() == window && stage.isShowing())
                    .map(w -> w.getScene().lookup(".tool-bar"))
                    .filter(ToolBar.class::isInstance).map(ToolBar.class::cast).findFirst().orElseThrow();
            var button = toolbar.getItems().stream().filter(ToggleButton.class::isInstance).map(ToggleButton.class::cast)
                    .filter(b -> b.getTooltip().getText().equals(buttonLabel)).findFirst().orElseThrow();
            button.fire();
        });
        runOnFxThread(() -> {
            var editor = assertInstanceOf(TextEditorPane.class, view.lookup(".text-editor-pane"));
            assertSame(editor, view.getScene().getFocusOwner());
            assertEquals(cell, view.getDelegate().getEditingCell().orElseThrow());
            assertEquals(cell.getText().toString(), editor.getText().toString());
            var font = editor.getText().runAt(0).getFontDef();
            assertEquals(Boolean.TRUE, buttonLabel.equals("Bold") ? font.getBold() : font.getItalic(),
                    "the toolbar applied " + buttonLabel + " before commit");
            press(editor, KeyCode.ENTER);
            assertFalse(view.getDelegate().isEditing());
            assertEquals(CellType.TEXT, cell.getCellType(), "a formatting-only edit must preserve the text cell type");
            var savedFont = cell.getText().runAt(0).getFontDef();
            assertEquals(Boolean.TRUE, buttonLabel.equals("Bold") ? savedFont.getBold() : savedFont.getItalic(),
                    "the workbook retained " + buttonLabel + " after commit");
        });
    }

    private static <T> T onFxThread(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(10, TimeUnit.SECONDS);
    }

    private static void runOnFxThread(Runnable action) throws Exception {
        var task = new FutureTask<Void>(action, null);
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }

    private static void press(Node target, KeyCode code) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }
}
