package com.fongmi.android.tv.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.fongmi.android.tv.api.config.DepotManager;
import com.fongmi.android.tv.bean.Depot;
import com.fongmi.android.tv.databinding.AdapterConfigBinding;

import java.util.Collections;
import java.util.List;

public class DepotAdapter extends RecyclerView.Adapter<DepotAdapter.ViewHolder> {

    private final OnClickListener listener;
    private List<Depot> mItems = Collections.emptyList();
    private int type;

    public DepotAdapter(OnClickListener listener) {
        this.listener = listener;
    }

    public interface OnClickListener {
        void onItemClick(Depot item);
    }

    public DepotAdapter addAll(int type) {
        this.type = type;
        this.mItems = DepotManager.getItems(type);
        return this;
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new ViewHolder(AdapterConfigBinding.inflate(LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        Depot item = mItems.get(position);
        boolean active = DepotManager.isActive(type, item);
        holder.binding.text.setText(active ? "✓ " + item.getName() : item.getName());
        holder.binding.text.setSelected(active);
        holder.binding.text.setOnClickListener(v -> listener.onItemClick(item));
        holder.binding.delete.setVisibility(View.GONE);
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {

        private final AdapterConfigBinding binding;

        public ViewHolder(@NonNull AdapterConfigBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
