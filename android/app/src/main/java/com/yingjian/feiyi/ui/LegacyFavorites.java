package com.yingjian.feiyi.ui;

import com.yingjian.feiyi.data.Models.Heritage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** The pre-cloud app stored one boolean per guest or API URL + account subject and catalog ID. */
final class LegacyFavorites {
    private final Predicate<String> selected;
    private final Consumer<String> remove;

    LegacyFavorites(Predicate<String> selected, Consumer<String> remove) {
        this.selected = selected;
        this.remove = remove;
    }

    boolean contains(String scope, long id) {
        return !scope.isEmpty() && id > 0 && selected.test(scope + "/" + id);
    }

    void discard(String scope, long id) {
        if (contains(scope, id)) remove.accept(scope + "/" + id);
    }

    // Once a remote item is confirmed, it belongs to the cloud list. A later deletion
    // on any device must not resurrect it from the old local flags.
    void acknowledge(String scope, List<Heritage> confirmed) {
        if (scope.equals("guest")) return;
        for (Heritage item : confirmed) discard(scope, item.id);
    }

    List<Heritage> localItems(String scope, List<Heritage> catalog) {
        List<Heritage> items = new ArrayList<>();
        for (Heritage item : catalog) {
            if (contains(scope, item.id)) items.add(item);
        }
        return items;
    }
}
