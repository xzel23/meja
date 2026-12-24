package com.dua3.meja.fx.samples;

import com.dua3.meja.model.Cell;
import com.dua3.meja.model.CellType;
import com.dua3.meja.ui.fx.FxSheetView;
import com.dua3.meja.ui.fx.FxWorkbookView;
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
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.*;

class FxShowTestXlsxTest {

    private static final int FX_TIMEOUT_SECONDS = 10;
    private static final int SHOW_TIMEOUT_SECONDS = 30;

    private static Thread fxThread;

    @BeforeAll
    static void initJavaFx() throws Exception {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // The toolkit is already running.
        }
        fxThread = onFxThread("initialize the JavaFX test", FX_TIMEOUT_SECONDS, () -> {
            Platform.setImplicitExit(false);
            return Thread.currentThread();
        });
    }

    @Test
    void commitsSuccessiveFormattingEditsInTheDisplayedWorkbook() throws Exception {
        // JavaFX constructs the application on the launcher thread. Loading test.xlsx happens here.
        var sample = new FxShowTestXlsx();
        var stage = onFxThread("show the sample workbook", SHOW_TIMEOUT_SECONDS, () -> {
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
                runOnFxThread("set the numeric-looking text", () -> cell.set("00123"));
                checkRepeatedFormatting(view, cell, "00123");
            } finally {
                runOnFxThread("close the sample window", () -> {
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
        runOnFxThread("start cell editing", () -> {
            view.setCurrentCell(cell.getRowNumber(), cell.getColumnNumber());
            view.startEditing();
        });
        runOnFxThread("apply " + buttonLabel + " from the toolbar", () -> {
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
        runOnFxThread("commit the " + buttonLabel + " edit", () -> {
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

    private static <T> T onFxThread(String operation, int timeoutSeconds, Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        Platform.runLater(task);
        try {
            return task.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            task.cancel(false);
            var failure = new AssertionError("Timed out after " + timeoutSeconds + " seconds waiting to " + operation, e);
            if (fxThread != null) {
                var stack = new IllegalStateException(fxThread.getName() + " (" + fxThread.getState() + ")");
                stack.setStackTrace(fxThread.getStackTrace());
                failure.addSuppressed(stack);
            }
            throw failure;
        }
    }

    private static void runOnFxThread(String operation, Runnable action) throws Exception {
        onFxThread(operation, FX_TIMEOUT_SECONDS, () -> {
            action.run();
            return null;
        });
    }

    private static void press(Node target, KeyCode code) {
        Event.fireEvent(target, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, false, false, false));
    }
}
