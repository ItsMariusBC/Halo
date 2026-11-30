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

package com.clyse.halo.sheet.behavior.bottom;

import android.view.View;

import androidx.annotation.NonNull;

import com.clyse.halo.R;
import com.clyse.halo.sheet.SheetCoordinator;
import com.clyse.halo.sheet.SheetDialog;
import com.clyse.halo.sheet.SheetType;
import com.clyse.halo.sheet.behavior.SheetBehavior;
import com.clyse.halo.themes.ThemedActivity;

public class BottomSheetDialog extends SheetDialog {
    private SheetCoordinator container;

    public BottomSheetDialog(ThemedActivity activity, int themeResId) {
        super(activity, themeResId);
    }

    @Override
    protected SheetCoordinator getContainer() {
        if (container == null) {
            container = (SheetCoordinator) View.inflate(getContext(), R.layout.bottom_sheet_dialog, null);

            sheet = container.findViewById(R.id.design_bottom_sheet);
            behavior = SheetBehavior.from(sheet);
        }

        return container;
    }

    @NonNull
    @Override
    public SheetType getType() {
        return SheetType.BOTTOM_SHEET;
    }
}
