/*
 * Copyright (C) 2026 Yutila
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

package com.stario.launcher.apps.categories

import android.view.LayoutInflater
import android.view.View
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.stario.launcher.R
import com.stario.launcher.activities.settings.Label
import com.stario.launcher.activities.settings.RowIcon
import com.stario.launcher.activities.settings.Section
import com.stario.launcher.activities.settings.SectionTitle
import com.stario.launcher.activities.settings.ViewCenterVertically
import com.stario.launcher.activities.settings.rowBackground
import com.stario.launcher.apps.CategoryManager
import com.stario.launcher.themes.DmSansMedium
import com.stario.launcher.themes.DmSansRegular
import com.stario.launcher.themes.StarioTheme
import com.stario.launcher.themes.ThemedActivity
import com.stario.launcher.themes.viewTextStyle
import com.stario.launcher.ui.dialogs.ActionDialog
import java.util.UUID

private const val ICONS_PER_ROW = 6

/**
 * Creates a category, or changes the name and the icon of one. A category the user created
 * can also be deleted from here.
 *
 * @param identifier the category to change, `null` to create one
 * @param onDone told the category once it is created or saved
 */
class CategoryEditDialog @JvmOverloads constructor(
    activity: ThemedActivity,
    private val identifier: UUID?,
    private val onDone: (UUID) -> Unit = {}
) : ActionDialog(activity) {
    override fun inflateContent(inflater: LayoutInflater): View = ComposeView(activity).apply {
        setContent {
            StarioTheme(activity) {
                CategoryEditor(identifier, onSaved = { saved ->
                    onDone(saved)
                    dismiss()
                }, onDeleted = ::dismiss)
            }
        }
    }

    override fun blurBehind(): Boolean = true

    override fun getDesiredInitialState(): Int = BottomSheetBehavior.STATE_EXPANDED
}

@Composable
private fun CategoryEditor(identifier: UUID?, onSaved: (UUID) -> Unit, onDeleted: () -> Unit) {
    val manager = CategoryManager.getInstance()
    var name by remember { mutableStateOf(identifier?.let { manager.getCategoryName(it) }.orEmpty()) }
    var icon by remember { mutableStateOf(identifier?.let { CategoryIcons.of(it) }) }
    var taken by remember { mutableStateOf(false) }

    fun save() {
        val saved = if (identifier == null) {
            manager.createCategory(name)
        } else {
            identifier.takeIf { manager.renameCategory(it, name) }
        }

        if (saved == null) {
            taken = name.isNotBlank()
            return
        }

        // The icon of its family is not saved, so the category follows it
        val chosen = icon?.takeIf { it != CategoryIcons.default(saved) }
        manager.setCategoryIcon(saved, CategoryIcons.CHOICES.firstOrNull { it.second == chosen }?.first)

        onSaved(saved)
    }

    Column(
        Modifier
            .nestedScroll(rememberNestedScrollInteropConnection())
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        SectionTitle(if (identifier == null) R.string.category_new else R.string.category_edit, first = true)
        NameField(name, autoFocus = identifier == null, onChange = {
            name = it
            taken = false
        }, onDone = ::save)

        if (taken) {
            BasicText(
                stringResource(R.string.category_name_warning),
                style = viewTextStyle(16.sp, DmSansRegular, MaterialTheme.colorScheme.error),
                modifier = Modifier.padding(start = 10.dp, top = 8.dp)
            )
        }

        SectionTitle(R.string.category_icon)
        IconGrid(icon ?: R.drawable.ic_family_other) { icon = it }

        Spacer(Modifier.size(30.dp))
        SaveButton(if (identifier == null) R.string.category_create else R.string.category_save, ::save)

        if (identifier != null && manager.isCustom(identifier)) {
            Spacer(Modifier.size(30.dp))
            DeleteRow(manager.get(identifier)?.size ?: 0) {
                manager.deleteCategory(identifier)
                onDeleted()
            }
        }
    }
}

/** The field the name of a category is typed in, in the look of the other fields of the app. */
@Composable
internal fun NameField(value: String, autoFocus: Boolean, onChange: (String) -> Unit, onDone: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val style = viewTextStyle(18.sp, DmSansRegular, colors.onPrimaryContainer, false)

    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surfaceContainerHigh)
            .border(1.dp, colors.outline, RoundedCornerShape(10.dp))
            .padding(15.dp),
        decorationBox = { field ->
            Box {
                if (value.isEmpty()) {
                    BasicText(stringResource(R.string.category_name), style = style.copy(color = colors.outline))
                }

                field()
            }
        }
    )

    if (autoFocus) {
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

@Composable
private fun IconGrid(@DrawableRes selected: Int, onSelect: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme

    Section {
        CategoryIcons.CHOICES.chunked(ICONS_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                row.forEach { (_, icon) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .rowBackground(onClick = { onSelect(icon) })
                            .then(
                                if (icon == selected) {
                                    Modifier.border(2.dp, colors.primary, RoundedCornerShape(5.dp))
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(painterResource(icon), null, Modifier.size(26.dp))
                    }
                }

                repeat(ICONS_PER_ROW - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SaveButton(label: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme

    BasicText(
        stringResource(label),
        style = viewTextStyle(18.sp, DmSansMedium, colors.onPrimary).copy(textAlign = TextAlign.Center),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(colors.primary)
            .clickable(onClick = onClick)
            .padding(vertical = 16.dp)
    )
}

@Composable
private fun DeleteRow(applications: Int, onDelete: () -> Unit) {
    Section {
        Row(
            modifier = Modifier
                .rowBackground(onClick = onDelete)
                .padding(15.dp),
            verticalAlignment = ViewCenterVertically
        ) {
            RowIcon(R.drawable.ic_delete)

            Column(Modifier.weight(1f)) {
                Label(stringResource(R.string.category_delete))

                if (applications > 0) {
                    Label(
                        pluralStringResource(R.plurals.category_delete_detail, applications, applications),
                        Modifier.padding(top = 4.dp),
                        size = 16.sp, font = DmSansRegular, tight = false
                    )
                }
            }
        }
    }
}
