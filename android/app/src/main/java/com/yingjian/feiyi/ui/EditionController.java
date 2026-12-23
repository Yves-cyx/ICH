package com.yingjian.feiyi.ui;

import android.content.Context;
import android.os.Bundle;
import android.os.Parcelable;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.RelativeSizeSpan;
import android.text.style.StyleSpan;
import android.graphics.Typeface;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.data.Models.Heritage;
import com.yingjian.feiyi.databinding.PageDiscoverBinding;
import java.util.List;
import java.util.function.Consumer;

/** Holds the reader's place across tabs without keeping the old view hierarchy. */
final class EditionController {
    private String category = "", query = "";
    private boolean searching, interactive, loomFirst, refreshRequested;
    private Parcelable position;
    private PageDiscoverBinding page;
    private GalleryAdapter adapter;
    private FeiyiViewModel model;
    private TextView[] filters;

    void restore(Context context, Bundle saved) {
        loomFirst = context.getSharedPreferences("edition", Context.MODE_PRIVATE).getBoolean("loomFirst", false);
        if (saved == null) return;
        query = saved.getString("catalogQuery", "");
        category = saved.getString("editionCategory", "");
        position = saved.getParcelable("catalogPosition");
        searching = saved.getBoolean("editionSearch", !query.isEmpty());
        interactive = saved.getBoolean("editionInteractive");
    }

    void save(Bundle out) {
        remember();
        out.putString("editionCategory", category);
        out.putString("catalogQuery", query);
        out.putParcelable("catalogPosition", position);
        out.putBoolean("editionSearch", searching);
        out.putBoolean("editionInteractive", interactive);
    }

    void detach() {
        remember();
        page = null;
        adapter = null;
        filters = null;
        refreshRequested = false;
    }

    void reset() {
        query = category = "";
        position = null;
        searching = interactive = false;
        if (page == null) return;
        page.searchQuery.setText("");
        setSearching(false);
        update(true);
    }

    boolean onBack() {
        if (page == null) return false;
        if (searching) {
            setSearching(false);
            return true;
        }
        if (interactive || !category.isEmpty()) {
            reset();
            return true;
        }
        return false;
    }

    private void remember() {
        if (page != null && adapter.getItemCount() > 0 && page.items.getChildCount() > 0)
            position = page.items.getLayoutManager().onSaveInstanceState();
    }

    void attach(PageDiscoverBinding view, FeiyiViewModel data, CatalogCoverLoader loader, Consumer<Heritage> open) {
        page = view;
        model = data;
        Context context = page.getRoot().getContext();
        adapter = new GalleryAdapter(loader, open);
        int columns = context.getResources().getConfiguration().screenWidthDp >= 580 ? 2 : 1;
        page.items.setLayoutManager(columns == 1 ? new LinearLayoutManager(context) : new GridLayoutManager(context, columns));
        if (columns > 1) {
            int gap = Math.round(7 * context.getResources().getDisplayMetrics().density);
            page.items.addItemDecoration(new androidx.recyclerview.widget.RecyclerView.ItemDecoration() {
                @Override public void getItemOffsets(android.graphics.Rect out, View child,
                        androidx.recyclerview.widget.RecyclerView parent, androidx.recyclerview.widget.RecyclerView.State state) {
                    int column = ((GridLayoutManager.LayoutParams) child.getLayoutParams()).getSpanIndex();
                    if (column == 0) out.right = gap;
                    else out.left = gap;
                }
            });
        }
        page.items.setItemAnimator(null);
        page.items.setAdapter(adapter);
        filters = new TextView[] {page.all, page.craft, page.stage, page.music};
        for (TextView filter : filters) {
            filter.setOnClickListener(v -> {
                category = v == page.all ? "" : filter.getText().toString();
                if (v == page.all) interactive = false;
                update(true);
            });
        }
        page.search.setOnClickListener(v -> setSearching(!searching));
        page.clearSearch.setOnClickListener(v -> page.searchQuery.setText(""));
        page.options.setOnClickListener(v -> options(context));
        page.searchQuery.setText(query);
        page.searchQuery.setSelection(query.length());
        page.searchQuery.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable text) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) {
                if (view != page) return;
                query = text.toString();
                update(true);
            }
        });
        page.searchQuery.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            hideKeyboard();
            return true;
        });
        page.retry.setOnClickListener(v -> {
            if (model.catalog.getValue().isEmpty()) model.loadCatalog();
            else reset();
        });
        searchAppearance();
        page.getRoot().requestFocus();
        update(false);
    }

    private void options(Context context) {
        String[] items = {context.getString(R.string.edition_switch) + (loomFirst ? "  ·  制瓷开篇" : "  ·  缂丝开篇"),
                context.getString(interactive ? R.string.edition_restore : R.string.edition_interactive),
                context.getString(R.string.edition_refresh)};
        PageDiscoverBinding current = page;
        new MaterialAlertDialogBuilder(context).setTitle(R.string.edition_options)
                .setItems(items, (d, which) -> {
                    if (current != page) return;
                    if (which == 2) {
                        refreshRequested = true;
                        model.loadCatalog();
                        return;
                    }
                    if (which == 0) {
                        loomFirst = !loomFirst;
                        context.getSharedPreferences("edition", Context.MODE_PRIVATE).edit()
                                .putBoolean("loomFirst", loomFirst).apply();
                        reset();
                    } else {
                        interactive = !interactive;
                        update(true);
                    }
                }).setNegativeButton(R.string.cancel, null).show();
    }

    private void hideKeyboard() {
        Context context = page.getRoot().getContext();
        ((InputMethodManager) context.getSystemService(Context.INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(page.searchQuery.getWindowToken(), 0);
        page.getRoot().requestFocus();
    }

    private void setSearching(boolean enabled) {
        searching = enabled;
        searchAppearance();
        if (!enabled) {
            hideKeyboard();
            if (!query.isEmpty()) page.searchQuery.setText("");
        } else {
            var field = page.searchQuery;
            field.requestFocus();
            field.post(() -> {
                if (field.isShown() && field.hasFocus()) ((InputMethodManager) field.getContext()
                        .getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(field, InputMethodManager.SHOW_IMPLICIT);
            });
        }
    }

    private void searchAppearance() {
        page.heading.setVisibility(searching ? View.GONE : View.VISIBLE);
        page.searchQuery.setVisibility(searching ? View.VISIBLE : View.GONE);
        page.options.setVisibility(searching ? View.GONE : View.VISIBLE);
        page.search.setImageResource(searching ? R.drawable.ic_back : R.drawable.edition_search);
        page.search.setContentDescription(page.search.getContext().getString(
                searching ? R.string.edition_close : R.string.edition_search));
    }

    void update(boolean start) {
        if (page == null) return;
        Context context = page.getRoot().getContext();
        List<Heritage> entries = model.catalog.getValue();
        var sheets = CatalogEdition.compose(model.matchingCatalog(query, category),
                query, category, interactive, loomFirst);
        int count = 0;
        for (CatalogEdition.Sheet sheet : sheets) count += sheet.entries().size();
        for (TextView label : filters) {
            boolean active = label == page.all ? category.isEmpty() : category.equals(label.getText().toString());
            label.setSelected(active);
            if (active) page.categories.mark(label);
            label.getPaint().setFakeBoldText(active);
            label.invalidate();
        }
        page.options.setColorFilter(context.getColor(interactive ? R.color.edition_accent : R.color.edition_ink));
        page.clearSearch.setVisibility(searching && !query.isEmpty() ? View.VISIBLE : View.GONE);
        String caption = (interactive ? "可体验 " : "") + context.getString(R.string.edition_total, count);
        SpannableString total = new SpannableString(caption);
        int number = caption.indexOf(Integer.toString(count));
        if (number >= 0) {
            total.setSpan(new StyleSpan(Typeface.ITALIC), number, caption.length() - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            total.setSpan(new RelativeSizeSpan(1.09f), number, caption.length() - 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        page.count.setText(total);
        adapter.submit(sheets);
        page.items.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        page.empty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        String note = model.catalogNote.getValue();
        if (count == 0) {
            if (entries.isEmpty()) {
                page.message.setText(note != null ? note : "正在展开图鉴…");
                page.retry.setVisibility(note == null ? View.GONE : View.VISIBLE);
                page.retry.setText(R.string.reload);
            } else {
                page.message.setText(R.string.catalog_empty_search);
                page.retry.setVisibility(View.VISIBLE);
                page.retry.setText(R.string.edition_restore);
            }
        }
        if (refreshRequested && !model.refreshingCatalog()) {
            refreshRequested = false;
            Snackbar.make(page.getRoot(), note != null ? note :
                    context.getString(R.string.edition_ready, entries.size()), Snackbar.LENGTH_SHORT).show();
        }
        if (start) {
            position = null;
            // A spread is taller than the viewport. Align its top even if row 0 was partly visible.
            ((LinearLayoutManager) page.items.getLayoutManager()).scrollToPositionWithOffset(0, 0);
        } else if (position != null && count > 0) {
            page.items.getLayoutManager().onRestoreInstanceState(position);
            position = null;
        }
    }
}
