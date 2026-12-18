package com.yingjian.feiyi.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.yingjian.feiyi.R;
import com.yingjian.feiyi.data.Models.CraftWork;
import com.yingjian.feiyi.databinding.ItemCloudCraftWorkBinding;
import java.util.Objects;
import java.util.function.Consumer;

final class CloudCraftWorksAdapter extends ListAdapter<CraftWork, CloudCraftWorksAdapter.Card> {
    private final Consumer<CraftWork> open;

    CloudCraftWorksAdapter(Consumer<CraftWork> open) {
        super(new DiffUtil.ItemCallback<>() {
            @Override public boolean areItemsTheSame(@NonNull CraftWork a, @NonNull CraftWork b) { return a.id == b.id; }
            @Override public boolean areContentsTheSame(@NonNull CraftWork a, @NonNull CraftWork b) {
                return Objects.equals(a.title, b.title) && Objects.equals(a.kind, b.kind)
                        && Objects.equals(a.createdAt, b.createdAt);
            }
        });
        this.open = open;
    }

    @NonNull @Override public Card onCreateViewHolder(@NonNull ViewGroup parent, int type) {
        return new Card(ItemCloudCraftWorkBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override public void onBindViewHolder(@NonNull Card card, int position) {
        CraftWork work = getItem(position);
        Context context = card.itemView.getContext();
        card.views.name.setText(work.title);
        String kindLabel = kindLabel(context, work.kind);
        String date = work.createdAt != null && work.createdAt.length() >= 10
                ? work.createdAt.substring(0, 10) : "";
        card.views.meta.setText(date.isEmpty() ? kindLabel : context.getString(R.string.combined_label, kindLabel, date));
        card.views.actions.setOnClickListener(view -> open.accept(work));
        card.itemView.setOnClickListener(view -> open.accept(work));
    }

    private String kindLabel(Context context, String kind) {
        if ("paper_cut".equals(kind)) return context.getString(R.string.paper_cutting);
        if ("tie_dye".equals(kind)) return context.getString(R.string.craft_dye_title);
        return context.getString(R.string.craft_type_title);
    }

    static final class Card extends RecyclerView.ViewHolder {
        final ItemCloudCraftWorkBinding views;
        Card(ItemCloudCraftWorkBinding views) { super(views.getRoot()); this.views = views; }
    }
}
