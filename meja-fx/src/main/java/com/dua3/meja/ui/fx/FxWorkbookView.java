
/*
 * Copyright 2015 Axel Howind (axel@dua3.com).
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */
package com.dua3.meja.ui.fx;

import com.dua3.meja.model.Sheet;
import com.dua3.meja.model.Workbook;
import com.dua3.meja.model.WorkbookEvent;
import com.dua3.meja.ui.WorkbookView;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.FloatProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyObjectProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleFloatProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.event.EventTarget;
import javafx.geometry.Side;
import javafx.scene.control.SelectionModel;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.Flow;
import java.util.stream.Stream;

/**
 * Swing component for displaying instances of class {@link Workbook}.
 *
 * @author axel
 */
public class FxWorkbookView extends BorderPane implements WorkbookView<FxSheetView>, Flow.Subscriber<WorkbookEvent> {
    private static final Logger LOG = LogManager.getLogger(FxWorkbookView.class);

    private final TabPane content;
    private final ObjectProperty<@Nullable Workbook> workbookProperty = new SimpleObjectProperty<>();
    private final ObjectProperty<FxSheetView> currentViewProperty = new SimpleObjectProperty<>();
    private final FloatProperty currentViewZoomProperty = new SimpleFloatProperty();
    private final BooleanProperty editableProperty = new SimpleBooleanProperty(false);
    private final ObjectProperty<@Nullable Pane> toolbarParentProperty = new SimpleObjectProperty<>();

    private static final class SheetTab extends Tab {
        private final FxSheetView sheetView;

        SheetTab(FxSheetView sheetView) {
            super(sheetView.getSheet().getSheetName());
            this.sheetView = sheetView;
            setClosable(false);
            // Prism can force canvas rendering even inside hidden tab content.
            selectedProperty().addListener((obs, wasSelected, selected) -> setContent(selected ? sheetView : null));
        }
    }

    /**
     * Construct a new {@code WorkbookView}.
     */
    public FxWorkbookView() {
        content = new TabPane();
        content.setSide(Side.BOTTOM);
        content.getSelectionModel().selectedItemProperty().addListener((v, o, n) -> {
            Workbook workbook = workbookProperty.get();
            FxSheetView sheetView = n == null ? null : getSheetView(n);
            if (workbook != null && sheetView != null) {
                workbook.setCurrentSheet(sheetView.getSheet());
                currentViewProperty.set(sheetView);
                Platform.runLater(sheetView::requestFocus);
            }
        });
        currentViewProperty.addListener((v, o, n) -> {
            Workbook workbook = workbookProperty.get();
            if (workbook != null) {
                Sheet sheet = n.getSheet();
                workbook.setCurrentSheet(sheet);
                currentViewZoomProperty.set(sheet.getZoom());
            }
        });
        currentViewZoomProperty.addListener((v, o, n)
                -> getCurrentView().map(FxSheetView::getSheet).ifPresent(sheet -> sheet.setZoom(n.floatValue()))
        );

        setCenter(content);

        // prevent arrow keys from being consumed by the tab pane
        addArrowKeyFilter(content);
    }

    private void addArrowKeyFilter(EventTarget target) {
        target.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode().isArrowKey()) {
                getCurrentView().ifPresent(view -> {
                    if (!event.isConsumed()) {
                        view.onKeyPressed(event);
                    }
                });
            }
        });
    }

    /**
     * Provides the property representing the currently visible {@link FxSheetView}
     * in this workbook view.
     *
     * @return an {@link ObjectProperty} representing the current {@link FxSheetView}.
     */
    public ObjectProperty<FxSheetView> currentViewProperty() {
        return currentViewProperty;
    }

    /**
     * Provides the property representing the zoom level of the currently visible
     * {@link FxSheetView} within this workbook view.
     *
     * @return a {@link FloatProperty} representing the zoom level of the current view
     */
    public FloatProperty currentViewZoomProperty() {
        return currentViewZoomProperty;
    }

    /**
     * Get the {@link FxSheetView} that is currently visible.
     *
     * @return the {@link FxSheetView} displayed on the visible tab of this view
     */
    @Override
    public Optional<FxSheetView> getCurrentView() {
        return Optional.of(content)
                .map(TabPane::getSelectionModel)
                .map(SelectionModel::getSelectedItem)
                .map(FxWorkbookView::getSheetView);
    }

    @Override
    public Optional<FxSheetView> getViewForSheet(Sheet sheet) {
        return streamViews()
                .filter(sv -> sv.getSheet() == sheet)
                .findFirst();
    }

    /**
     * Creates a stream of {@link FxSheetView} instances from the tabs of the current workbook view.
     *
     * @return a {@link Stream} of {@link FxSheetView} instances representing the views for each tab
     */
    private Stream<FxSheetView> streamViews() {
        return content.getTabs().stream()
                .map(FxWorkbookView::getSheetView)
                .filter(Objects::nonNull);
    }

    private static @Nullable FxSheetView getSheetView(Tab tab) {
        if (tab instanceof SheetTab sheetTab) {
            return sheetTab.sheetView;
        }
        return tab.getContent() instanceof FxSheetView sheetView ? sheetView : null;
    }

    /**
     * Get view for sheet.
     *
     * @param sheetName name of the sheet
     * @return the view for the requested sheet or {@code null} if not found
     */
    public Optional<FxSheetView> getViewForSheet(String sheetName) {
        return streamViews()
                .filter(sv -> Objects.equals(sv.getSheet().getSheetName(), sheetName))
                .findFirst();
    }

    /**
     * Get Workbook.
     *
     * @return the workbook displayed
     */
    @Override
    public Optional<Workbook> getWorkbook() {
        return Optional.ofNullable(workbookProperty.get());
    }

    /**
     * Set editable state.
     *
     * @param editable set to {@code true} to allow editing of the displayed
     *                 workbook
     */
    @Override
    public void setEditable(boolean editable) {
        editableProperty.set(editable);
    }

    @Override
    public boolean isEditable() {
        return editableProperty.get();
    }

    /**
     * Set the workbook.
     *
     * @param workbook the workbook to display
     */
    @Override
    public void setWorkbook(@Nullable Workbook workbook) {
        content.getTabs().clear();

        if (subscription != null) {
            subscription.cancel();
            this.subscription = null;
        }

        workbookProperty.set(workbook);

        if (workbook != null) {
            content.getTabs().setAll(
                    workbook.sheets()
                            .map(sheet -> {
                                FxSheetView sheetView = new FxSheetView(sheet);
                                sheetView.toolbarParentProperty().bind(toolbarParentProperty);
                                sheetView.editableProperty().bind(editableProperty);
                                sheetView.setAllowOpenLinks(true);
                                return new SheetTab(sheetView);
                            })
                            .toList()
            );
            if (workbook.getSheetCount() > 0) {
                content.getSelectionModel().select(workbook.getCurrentSheetIndex());
            }

            workbook.subscribe(this);
        }
    }

    private Flow.@Nullable Subscription subscription = null;

    @Override
    public void onSubscribe(Flow.Subscription subscription) {
        if (this.subscription != null) {
            this.subscription.cancel();
        }
        this.subscription = subscription;
        this.subscription.request(Long.MAX_VALUE);
    }

    @Override
    public void onNext(WorkbookEvent item) {
        switch (item.type()) {
            case WorkbookEvent.SHEET_ADDED, WorkbookEvent.SHEET_REMOVED -> {
                LOG.debug("handling event: {}", item);
                setWorkbook(item.source());
            }
            default -> { /* do nothing */ }
        }
    }

    @Override
    public void onError(Throwable throwable) {
        LOG.error("error with subscription", throwable);
    }

    @Override
    public void onComplete() {
        LOG.debug("subscription completed");
        this.subscription = null;
    }

    /**
     * Get the workbook property (readonly).
     * @return the readonly property for the workbook
     */
    public ReadOnlyObjectProperty<@Nullable Workbook> workbookProperty() {
        return workbookProperty;
    }

    /**
     * Provides access to the property representing the parent container
     * of the toolbar in this workbook view.
     *
     * @return the property representing the toolbar's parent container
     */
    public ObjectProperty<@Nullable Pane> toolbarParentProperty() {
        return toolbarParentProperty;
    }

    /**
     * Sets the parent container for the toolbar in this workbook view.
     *
     * @param toolbarParent the {@link Pane} to set as the parent container of the toolbar.
     *                      Pass {@code null} to unset the toolbar's parent.
     */
    public void setToolbarParent(@Nullable Pane toolbarParent) {
        toolbarParentProperty.set(toolbarParent);
    }
}
