package com.dua3.meja.ui.fx;

import javafx.event.Event;
import javafx.scene.control.IndexedCell;
import javafx.scene.control.skin.VirtualFlow;

final class VirtualFlowWithHiddenScrollBars<T extends IndexedCell<?>> extends VirtualFlow<T> {
    private Runnable onLayout = () -> {};

    VirtualFlowWithHiddenScrollBars() {
        getChildren().remove(getVbar());
        getChildren().remove(getHbar());
        getVbar().setDisable(true);
        getHbar().setDisable(true);

        setPannable(false);
        setOnScroll(Event::consume);
    }

    void setOnLayout(Runnable onLayout) {
        this.onLayout = onLayout;
    }

    void scrollToNearestEdge(int index) {
        T last = getLastVisibleCell();
        if (last == null || index <= last.getIndex() || index >= getCellCount()) {
            scrollTo(index);
            return;
        }

        double viewportHeight = getVbar().isVisible() ? getVbar().getHeight() : getHeight();
        double distance = last.getLayoutY() + last.getHeight() - viewportHeight;
        // Preserve the live viewport when a burst moves several rows past the bottom.
        for (int i = last.getIndex() + 1; i <= index && distance < viewportHeight; i++) {
            distance += getCell(i).getHeight();
        }
        if (distance < viewportHeight) {
            scrollPixels(Math.max(0, distance));
        } else {
            scrollToTop(firstRowForBottomAlignment(index, viewportHeight));
        }

        // Layout may revise its size estimates after measuring the newly visible rows.
        layout();
        T target = getVisibleCell(index);
        if (target != null && target.getHeight() <= viewportHeight) {
            scrollToBottom(target);
        }
    }

    private int firstRowForBottomAlignment(int index, double viewportHeight) {
        int first = index;
        double height = getCell(index).getHeight();
        while (first > 0 && height < viewportHeight) {
            height += getCell(first - 1).getHeight();
            if (height > viewportHeight) {
                break;
            }
            first--;
        }
        return first;
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        onLayout.run();
    }
}
