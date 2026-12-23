package com.dua3.meja.ui.fx;

import com.dua3.meja.model.Cell;
import com.dua3.meja.model.Row;
import com.dua3.meja.model.Sheet;
import com.dua3.meja.model.SheetEvent;
import com.dua3.meja.model.SheetEvent.RowsAdded;
import com.dua3.utility.data.Pair;
import javafx.beans.property.FloatProperty;
import javafx.beans.property.IntegerProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyFloatProperty;
import javafx.beans.property.ReadOnlyIntegerProperty;
import javafx.beans.property.SimpleFloatProperty;
import javafx.beans.property.SimpleIntegerProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.ObservableListBase;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.Flow;
import java.util.function.Consumer;

/**
 * ObservableSheet is a wrapper around a Sheet that implements an observable list of Rows.
 * It extends {@code ObservableListBase<Row>} to provide the necessary observable list functionalities.
 * Internally, it subscribes to sheet events and updates the observable list accordingly.
 */
public class ObservableSheet extends ObservableListBase<Row> {
    private static final Logger LOG = LogManager.getLogger(ObservableSheet.class);

    private final Sheet sheet;
    private final List<Consumer<? super Sheet>> layoutListeners;
    private final FloatProperty zoomProperty;
    private final IntegerProperty columnCountProperty;
    private final IntegerProperty splitRowProperty;
    private final IntegerProperty splitColumnProperty;
    private final ObjectProperty<Cell> currentCellProperty;
    private final Consumer<Runnable> dispatchChange;
    private final ThreadLocal<Cell> publishedCurrentCell = new ThreadLocal<>();

    /**
     * Constructs an ObservableSheet that wraps a given {@code Sheet}.
     * This constructor subscribes an internal {@code SheetTracker} to the sheet
     * to monitor sheet events and update the observable list dynamically.
     *
     * @param sheet the sheet to wrap and observe
     */
    public ObservableSheet(Sheet sheet) {
        this(sheet, Runnable::run);
    }

    ObservableSheet(Sheet sheet, Consumer<Runnable> dispatchChange) {
        this.sheet = sheet;
        this.dispatchChange = dispatchChange;
        this.layoutListeners = new java.util.ArrayList<>();
        this.zoomProperty = new SimpleFloatProperty(sheet.getZoom());
        this.currentCellProperty = new SimpleObjectProperty<>(sheet.getCurrentCell());
        this.columnCountProperty = new SimpleIntegerProperty(sheet.getColumnCount());
        this.splitRowProperty = new SimpleIntegerProperty(sheet.getSplitRow());
        this.splitColumnProperty = new SimpleIntegerProperty(sheet.getSplitColumn());

        currentCellProperty.addListener((v, o, n) -> {
            if (n != o && n != publishedCurrentCell.get()) {
                sheet.setCurrentCell(n);
            }
        });

        this.sheet.subscribe(new SheetTracker());
    }

    @Override
    public Row get(int index) {
        return sheet.getRow(index);
    }

    @Override
    public int size() {
        return sheet.getRowCount();
    }

    /**
     * Adds a layout listener to the observable sheet.
     * The listener will be notified whenever the sheet's layout changes.
     *
     * @param listener the consumer to be notified of layout changes
     */
    public void addLayoutListener(Consumer<? super Sheet> listener) {
        layoutListeners.add(listener);
    }

    /**
     * Removes a layout listener from the observable sheet.
     *
     * @param listener the listener to remove
     * @return true if the listener was removed, false if it wasn't present
     */
    public boolean removeLayoutListener(Consumer<? super Sheet> listener) {
        return layoutListeners.remove(listener);
    }

    /**
     * Provides access to the zoom property of the observable sheet.
     * The zoom property is a {@link FloatProperty} that allows
     * for observing and modifying the zoom level of the underlying sheet.
     *
     * @return the zoom property of the observable sheet
     */
    public ReadOnlyFloatProperty zoomProperty() {
        return zoomProperty;
    }

    /**
     * Provides access to the column count property of the observable sheet.
     * This property represents the total number of columns in the sheet.
     *
     * @return the read-only column count property
     */
    public ReadOnlyIntegerProperty columnCountProperty() {
        return columnCountProperty;
    }

    /**
     * Provides access to the split row property of the observable sheet.
     * This property represents the row number where the sheet is split for frozen panes.
     *
     * @return the read-only split row property
     */
    public ReadOnlyIntegerProperty splitRowProperty() {
        return splitRowProperty;
    }

    /**
     * Provides access to the split column property of the observable sheet.
     * This property represents the column number where the sheet is split for frozen panes.
     *
     * @return the read-only split column property
     */
    public ReadOnlyIntegerProperty splitColumnProperty() {
        return splitColumnProperty;
    }

    /**
     * Provides access to the current cell property of the observable sheet.
     * This property represents the currently selected cell in the sheet.
     * The property value may be null if no cell is currently selected.
     *
     * @return the current cell property
     */
    public ObjectProperty<@Nullable Cell> currentCellProperty() {
        return currentCellProperty;
    }

    private void publishCurrentCell() {
        // Selection may have advanced since this notification was submitted.
        Cell cell = sheet.getCurrentCell().getLogicalCell();
        publishedCurrentCell.set(cell);
        try {
            currentCellProperty.set(cell);
        } finally {
            publishedCurrentCell.remove();
        }
    }

    @Override
    public boolean equals(@Nullable Object o) {
        if (this == o) return true;
        if (!(o instanceof ObservableSheet other)) return false;
        if (!super.equals(o)) return false;
        return Float.compare(zoomProperty.get(), other.zoomProperty.get()) == 0
                && columnCountProperty.get() == other.columnCountProperty.get()
                && splitRowProperty.get() == other.splitRowProperty.get()
                && splitColumnProperty.get() == other.splitColumnProperty.get()
                && Objects.equals(currentCellProperty.get(), other.currentCellProperty.get())
                && sheet.equals(other.sheet)
                && layoutListeners.equals(other.layoutListeners);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), sheet, layoutListeners, zoomProperty.get(), columnCountProperty.get(), splitRowProperty.get(), splitColumnProperty.get(), currentCellProperty.get());
    }

    private class SheetTracker implements Flow.Subscriber<SheetEvent> {

        private Flow.@Nullable Subscription subscription;

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            this.subscription.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(SheetEvent item) {
            switch (item) {
                case RowsAdded rowsAdded -> dispatchChange.accept(() -> {
                    beginChange();
                    nextAdd(rowsAdded.first(), rowsAdded.last());
                    endChange();
                });
                case SheetEvent.ZoomChanged zoomChanged -> dispatchChange.accept(() -> {
                    LOG.trace("zoom changed from {} to {}", zoomProperty.getValue(), zoomChanged.newValue());
                    zoomProperty.setValue(zoomChanged.newValue());
                });
                case SheetEvent.ColumnsAdded columnsAdded -> dispatchChange.accept(() -> {
                    LOG.trace("columns added");
                    columnCountProperty.setValue(sheet.getColumnCount());
                });
                case SheetEvent.ActiveCellChanged activeCellChanged when activeCellChanged.newValue() != null ->
                        dispatchChange.accept(ObservableSheet.this::publishCurrentCell);
                case SheetEvent.SplitChanged splitChanged -> dispatchChange.accept(() -> {
                    LOG.trace("split changed");
                    Pair<Integer, Integer> split = splitChanged.newValue();
                    assert split != null;
                    splitRowProperty.set(split.first());
                    splitColumnProperty.set(split.second());
                });
                case SheetEvent.LayoutChanged layoutChanged -> dispatchChange.accept(() -> {
                    LOG.trace("layout changed");
                    layoutListeners.forEach(listener -> listener.accept(sheet));
                });
                default -> { /* do nothing */ }
            }
        }

        @Override
        public void onError(Throwable throwable) {
            LOG.warn("error tracking sheet", throwable);
        }

        @Override
        public void onComplete() {
            LOG.warn("tracking sheet completed");
        }
    }
}
