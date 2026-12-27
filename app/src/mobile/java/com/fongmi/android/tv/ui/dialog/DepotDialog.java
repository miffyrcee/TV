package com.fongmi.android.tv.ui.dialog;

import android.content.Context;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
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
import com.fongmi.android.tv.utils.ResUtil;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

public class DepotDialog extends BaseAlertDialog implements DepotAdapter.OnClickListener {

    private DialogHistoryBinding binding;
    private ConfigListener listener;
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

    public void show(Fragment fragment) {
        show(fragment.getChildFragmentManager(), null);
    }

    private boolean isFull() {
        return getParentFragment() == null;
    }

    private boolean isRootMode() {
        return TextUtils.isEmpty(rootUrl);
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        listener = isFull() ? (ConfigListener) context : (ConfigListener) getParentFragment();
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
        if (isFull()) binding.recycler.setMaxHeight(ResUtil.dp2px(264));
        binding.recycler.addItemDecoration(new SpaceItemDecoration(1, 8));
        binding.recycler.setAdapter(isRootMode() ? adapter.addRoots(type) : adapter.addChildren(type, rootUrl));
    }

    private void onRefresh() {
        String activeUrl = DepotManager.getActiveUrl(type);
        if (!TextUtils.isEmpty(activeUrl)) {
            listener.setConfig(Config.find(activeUrl, type));
        }
    }

    @Override
    public void onRootClick(RootEntry entry) {
        DepotManager.selectRoot(type, entry.getUrl());
        listener.setConfig(Config.find(entry.getUrl(), type));
        dismiss();
    }

    @Override
    public void onExpandClick(RootEntry entry) {
        if (!entry.isDepot()) return;
        DepotDialog next = DepotDialog.create().type(type).root(entry.getUrl(), entry.getName());
        if (isFull()) {
            FragmentActivity activity = requireActivity();
            dismiss();
            next.show(activity);
        } else {
            Fragment parent = requireParentFragment();
            dismiss();
            next.show(parent);
        }
    }

    @Override
    public void onDeleteClick(RootEntry entry) {
        Config.delete(entry.getUrl(), type);
        if (adapter.removeRoot(entry) == 0) dismiss();
    }

    @Override
    public void onChildClick(Depot item) {
        DepotManager.selectChild(type, rootUrl, item.getUrl());
        listener.setConfig(Config.find(item, type));
        dismiss();
    }

    @Override
    public void onStart() {
        super.onStart();
        if (adapter.getItemCount() == 0) dismiss();
        else if (ResUtil.isLand(requireContext())) setWidth(0.5f);
    }
}
