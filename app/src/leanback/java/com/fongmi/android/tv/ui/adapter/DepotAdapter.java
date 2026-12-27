package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.api.config.DepotManager;
import com.fongmi.android.tv.api.config.DepotManager.RootEntry;
import com.fongmi.android.tv.bean.Depot;
import com.fongmi.android.tv.databinding.AdapterDepotBinding;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class DepotAdapter extends RecyclerView.Adapter<DepotAdapter.ViewHolder> {

    private final OnClickListener listener;
    private List<RootEntry> mRoots = Collections.emptyList();
    private List<Depot> mChildren = Collections.emptyList();
    private String rootUrl;
    private int type;

    public DepotAdapter(OnClickListener listener) {
        this.listener = listener;
    }

    public interface OnClickListener {
        void onRootClick(RootEntry entry);

        void onExpandClick(RootEntry entry);

        void onDeleteClick(RootEntry entry);

        void onChildClick(Depot item);
    }

    public DepotAdapter addRoots(int type) {
        this.type = type;
        this.rootUrl = null;
        this.mRoots = new ArrayList<>(DepotManager.getRoots(type));
        this.mChildren = Collections.emptyList();
        return this;
    }

    public DepotAdapter addChildren(int type, String rootUrl) {
        this.type = type;
        this.rootUrl = rootUrl;
        this.mRoots = Collections.emptyList();
        this.mChildren = new ArrayList<>(DepotManager.getItemsForRoot(type, rootUrl));
        return this;
    }

    public int removeRoot(RootEntry entry) {
        int position = mRoots.indexOf(entry);
        if (position == -1) return getItemCount();
        mRoots.remove(position);
        notifyItemRemoved(position);
        return getItemCount();
    }

    public boolean isRootMode() {
        return android.text.TextUtils.isEmpty(rootUrl);
    }

    @Override
    public int getItemCount() {
        return isRootMode() ? mRoots.size() : mChildren.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AdapterDepotBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        if (isRootMode()) {
            RootEntry entry = mRoots.get(position);
            boolean active = DepotManager.isRootActive(type, entry);
            holder.binding.text.setText(active ? "✓ " + entry.getDisplayName() : entry.getDisplayName());
            holder.binding.text.setSelected(active);
            holder.binding.text.setOnClickListener(v -> listener.onRootClick(entry));
            holder.binding.expand.setVisibility(entry.isDepot() ? View.VISIBLE : View.GONE);
            holder.binding.expand.setOnClickListener(v -> listener.onExpandClick(entry));
            holder.binding.delete.setVisibility(View.VISIBLE);
            holder.binding.delete.setOnClickListener(v -> listener.onDeleteClick(entry));
        } else {
            Depot item = mChildren.get(position);
            boolean active = DepotManager.isChildActive(type, rootUrl, item);
            holder.binding.text.setText(active ? "✓ " + item.getName() : item.getName());
            holder.binding.text.setSelected(active);
            holder.binding.text.setOnClickListener(v -> listener.onChildClick(item));
            holder.binding.expand.setVisibility(View.GONE);
            holder.binding.delete.setVisibility(View.GONE);
        }
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterDepotBinding binding;

        public ViewHolder(@NonNull AdapterDepotBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
