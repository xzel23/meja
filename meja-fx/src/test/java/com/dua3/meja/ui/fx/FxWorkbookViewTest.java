package com.dua3.meja.ui.fx;

import com.dua3.meja.model.generic.GenericSheet;
import com.dua3.meja.model.generic.GenericWorkbook;
import com.dua3.meja.model.generic.GenericWorkbookFactory;
import javafx.application.Platform;
import javafx.scene.control.TabPane;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class FxWorkbookViewTest {

    @BeforeAll
    static void initJavaFx() {
        try {
            Platform.startup(() -> {});
        } catch (IllegalStateException ignored) {
            // Already started
        }
    }

    @Test
    void testFxWorkbookViewLifecycle() throws Exception {
        var task = new FutureTask<Void>(() -> {
            FxWorkbookView view = new FxWorkbookView();
            assertTrue(view.getWorkbook().isEmpty());
            assertTrue(view.getCurrentView().isEmpty());

            GenericWorkbook wb = GenericWorkbookFactory.instance().create();
            GenericSheet s1 = wb.createSheet("S1");
            s1.getCell(0, 0).set("A");
            GenericSheet s2 = wb.createSheet("S2");
            s2.getCell(0, 0).set("B");

            view.setWorkbook(wb);
            assertTrue(view.getWorkbook().isPresent());
            assertSame(wb, view.getWorkbook().get());
            assertSame(wb, view.workbookProperty().get());

            // Editable
            view.setEditable(true);
            assertTrue(view.isEditable());
            view.setEditable(false);
            assertFalse(view.isEditable());

            // Toolbar parent
            Pane pane = new Pane();
            view.setToolbarParent(pane);
            assertSame(pane, view.toolbarParentProperty().get());

            // View for sheet
            Optional<FxSheetView> optV1 = view.getViewForSheet(s1);
            assertTrue(optV1.isPresent());
            assertSame(s1, optV1.get().getSheet());

            Optional<FxSheetView> optV2 = view.getViewForSheet("S2");
            assertTrue(optV2.isPresent());
            assertSame(s2, optV2.get().getSheet());

            TabPane tabs = (TabPane) view.getCenter();
            tabs.getSelectionModel().select(1);
            assertSame(optV2.get(), view.getCurrentView().orElseThrow());
            assertSame(optV2.get(), tabs.getTabs().get(1).getContent());
            assertNull(tabs.getTabs().get(0).getContent());
            tabs.getSelectionModel().select(0);
            assertSame(optV1.get(), tabs.getTabs().get(0).getContent());
            assertNull(tabs.getTabs().get(1).getContent());

            assertTrue(view.getViewForSheet("NonExistent").isEmpty());

            // Clear workbook
            view.setWorkbook(null);
            assertTrue(view.getWorkbook().isEmpty());
            assertTrue(view.getCurrentView().isEmpty());
        }, null);
        Platform.runLater(task);
        task.get(10, TimeUnit.SECONDS);
    }
}
