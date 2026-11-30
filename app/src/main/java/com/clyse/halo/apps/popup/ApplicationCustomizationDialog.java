/*
 * Copyright (C) 2026 Yutila
 * Copyright (C) 2026 Halo contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */

package com.clyse.halo.apps.popup;

import android.annotation.SuppressLint;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.transition.ChangeBounds;
import android.transition.TransitionManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.clyse.halo.R;
import com.clyse.halo.apps.LauncherApplication;
import com.clyse.halo.apps.ProfileManager;
import com.clyse.halo.apps.categories.CategoryPicker;
import com.clyse.halo.themes.ThemedActivity;
import com.clyse.halo.ui.dialogs.ActionDialog;

public class ApplicationCustomizationDialog extends ActionDialog {
    private final LauncherApplication application;

    private EditText label;

    public ApplicationCustomizationDialog(@NonNull ThemedActivity activity, LauncherApplication application) {
        super(activity);

        this.application = application;

        setOnDismissListener(dialog -> {
            ProfileManager manager = ProfileManager.getInstance();

            Editable newLabel = label.getText();
            if (newLabel != null) {
                manager.updateLabel(application.getInfo().packageName, newLabel.toString());
            }
        });
    }

    @SuppressLint("ClickableViewAccessibility")
    @NonNull
    @Override
    protected View inflateContent(LayoutInflater inflater) {
        View root = inflater.inflate(R.layout.pop_up_customize, null);

        RecyclerView icons = root.findViewById(R.id.icons);
        icons.setLayoutManager(new LinearLayoutManager(activity, LinearLayoutManager.HORIZONTAL, false));
        icons.setAdapter(new IconsRecyclerAdapter(activity, application, v -> dismiss()));

        View labelWarning = root.findViewById(R.id.label_warning);

        label = root.findViewById(R.id.label);
        label.setText(application.getLabel());
        label.setFocusable(true);
        label.setFocusableInTouchMode(true);
        label.setShowSoftInputOnFocus(true);
        label.setInputType(InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS |
                InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        label.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                if (editable.length() > 0) {
                    if (labelWarning.getVisibility() != View.GONE) {
                        TransitionManager.beginDelayedTransition((ViewGroup) root.getRootView(), new ChangeBounds());

                        labelWarning.setVisibility(View.GONE);
                    }
                } else if (labelWarning.getVisibility() != View.VISIBLE) {
                    TransitionManager.beginDelayedTransition((ViewGroup) root.getRootView(), new ChangeBounds());

                    labelWarning.setVisibility(View.VISIBLE);
                }
            }
        });

        CategoryPicker.attach(root.findViewById(R.id.category_picker), activity, application);

        root.findViewById(R.id.reset).setOnClickListener(view -> {
            String applicationLabel = application.getInfo()
                    .loadLabel(activity.getPackageManager()).toString();

            label.setText(applicationLabel);
            label.setSelection(applicationLabel.length());
        });

        root.findViewById(R.id.browse_all_icons).setOnClickListener(view -> {
            new IconPickerDialog(activity, application, this::dismiss).show();
        });

        return root;
    }

    @Override
    protected int getDesiredInitialState() {
        return BottomSheetBehavior.STATE_EXPANDED;
    }

    @Override
    protected boolean blurBehind() {
        return true;
    }
}
