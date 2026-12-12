package hu.kadam.boomerang.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import hu.kadam.boomerang.R
import hu.kadam.boomerang.core.TimeCode

/** The units offered next to the number. Weeks can still be typed as a code ("-2w"). */
private enum class DurationUnit(val minutes: Int, @StringRes val label: Int) {
    MINUTES(1, R.string.unit_min),
    HOURS(60, R.string.unit_h),
    DAYS(24 * 60, R.string.unit_d),
}

/**
 * Picks a duration as "number + unit" (e.g. 15 min, 2 hours, 3 days), between 1 minute and the
 * same one-year cap the "+"/"-" codes have. Used for the return delay and for recurrence; the
 * latter also passes [onTurnOff].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DurationDialog(
    title: String,
    text: String,
    initialMinutes: Int,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit,
    onTurnOff: (() -> Unit)? = null,
) {
    // Shown in the largest unit that divides it evenly: 120 → 2 hours, 2880 → 2 days.
    val initialUnit = DurationUnit.entries.last { initialMinutes % it.minutes == 0 }
    var unit by remember { mutableStateOf(initialUnit) }
    var unitMenuOpen by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    var amount by remember {
        val digits = (initialMinutes / initialUnit.minutes).toString()
        // All selected, so typing replaces it.
        mutableStateOf(TextFieldValue(digits, TextRange(0, digits.length)))
    }
    val minutes = amount.text.toLongOrNull()?.times(unit.minutes)
    val valid = minutes != null && minutes in 1..TimeCode.MAX_MINUTES
    val save = { if (valid) onSave(minutes!!.toInt()) }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, modifier = Modifier.weight(1f))
                // The explanation stays hidden until asked for.
                IconButton(onClick = { showInfo = !showInfo }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_info),
                        contentDescription = stringResource(R.string.info),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        text = {
            Column {
                if (showInfo) {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 16.dp),
                    )
                }
                // Number on the left, unit dropdown on the right.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { new ->
                            if (new.text.length <= 6 && new.text.all(Char::isDigit)) amount = new
                        },
                        singleLine = true,
                        isError = amount.text.isNotEmpty() && !valid,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester),
                    )
                    Spacer(Modifier.width(12.dp))
                    ExposedDropdownMenuBox(
                        expanded = unitMenuOpen,
                        onExpandedChange = { unitMenuOpen = it },
                        modifier = Modifier.weight(1.3f),
                    ) {
                        OutlinedTextField(
                            value = stringResource(unit.label),
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = unitMenuOpen) },
                            modifier = Modifier.menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                        )
                        ExposedDropdownMenu(expanded = unitMenuOpen, onDismissRequest = { unitMenuOpen = false }) {
                            DurationUnit.entries.forEach { option ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(option.label)) },
                                    onClick = {
                                        unit = option
                                        unitMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
                if (amount.text.isNotEmpty() && !valid) {
                    Text(
                        stringResource(R.string.duration_range),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = save, enabled = valid) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (onTurnOff != null) {
                    TextButton(onClick = onTurnOff) { Text(stringResource(R.string.repeat_turn_off)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}
