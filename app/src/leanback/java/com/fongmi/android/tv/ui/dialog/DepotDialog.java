package com.fongmi.android.tv.ui.dialog;

import android.text.TextUtils;

import androidx.fragment.app.FragmentActivity;
import androidx.viewbinding.ViewBinding;

import com.fongmi.android.tv.R;
import com.fongmi.android.tv.api.config.DepotManager;
import com.fongmi.android.tv.api.config.DepotManager.RootEntry;
import com.fongmi.android.tv.bean.Config;
import com.fongmi.android.tv.bean.Depot;
import com.fongmi.android.tv.databinding.DialogHistoryBinding;
import com.fongmi.android.tv.impl.ConfigListener;
import com.fongmi.android.tv.ui.adapter.DepotAdapter;
import com.fongmi.android.tv.ui.custom.SpaceItemDecoration;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class DepotDialog extends BaseAlertDialog implements DepotAdapter.OnClickListener {

    private DialogHistoryBinding binding;
    private DepotAdapter adapter;
    private String rootUrl;
    private String rootName;
    private int type;

    public static DepotDialog create() {
        return new DepotDialog();
    }

    public DepotDialog vod() {
        type = 0;
        return this;
    }

    public DepotDialog live() {
        type = 1;
        return this;
    }

    public DepotDialog type(int type) {
        this.type = type;
        return this;
    }

    public DepotDialog root(String rootUrl, String rootName) {
        this.rootUrl = rootUrl;
        this.rootName = rootName;
        return this;
    }

    public void show(FragmentActivity activity) {
        show(activity.getSupportFragmentManager(), null);
    }

    private boolean isRootMode() {
        return TextUtils.isEmpty(rootUrl);
    }

    @Override
    protected ViewBinding getBinding() {
        return binding = DialogHistoryBinding.inflate(getLayoutInflater());
    }

    @Override
    protected MaterialAlertDialogBuilder getBuilder() {
        MaterialAlertDialogBuilder b = builder()
                .setTitle(isRootMode() ? getString(R.string.setting_depot) : (TextUtils.isEmpty(rootName) ? rootUrl : rootName))
                .setView(getBinding().getRoot());
        if (isRootMode()) {
            b.setPositiveButton(R.string.setting_depot_refresh, (dialog, which) -> onRefresh());
        }
        return b;
    }

    @Override
    protected void initView() {
        adapter = new DepotAdapter(this);
        binding.recycler.setItemAnimator(null);
        binding.recycler.setHasFixedSize(false);
        binding.recycler.addItemDecoration(new SpaceItemDecoration(1, 16));
        binding.recycler.setAdapter(isRootMode() ? adapter.addRoots(type) : adapter.addChildren(type, rootUrl));
    }

    private void onRefresh() {
        String activeUrl = DepotManager.getActiveUrl(type);
        if (!TextUtils.isEmpty(activeUrl)) {
            ((ConfigListener) requireActivity()).setConfig(Config.find(activeUrl, type));
        }
    }

    @Override
    public void onRootClick(RootEntry entry) {
        DepotManager.selectRoot(type, entry.getUrl());
        ((ConfigListener) requireActivity()).setConfig(Config.find(entry.getUrl(), type));
        dismiss();
    }

    @Override
    public void onExpandClick(RootEntry entry) {
        if (!entry.isDepot()) return;
        FragmentActivity activity = requireActivity();
        dismiss();
        DepotDialog.create().type(type).root(entry.getUrl(), entry.getName()).show(activity);
    }

    @Override
    public void onDeleteClick(RootEntry entry) {
        Config.delete(entry.getUrl(), type);
        if (adapter.removeRoot(entry) == 0) dismiss();
    }

    @Override
    public void onChildClick(Depot item) {
        DepotManager.selectChild(type, rootUrl, item.getUrl());
        ((ConfigListener) requireActivity()).setConfig(Config.find(item, type));
        dismiss();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (adapter.getItemCount() == 0) dismiss();
        else setWidth(0.45f);
    }
}
