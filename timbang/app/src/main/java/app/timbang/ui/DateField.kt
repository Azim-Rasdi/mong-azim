package app.timbang.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** The Material date picker speaks in UTC midnights, whatever the phone's time zone. */
internal fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun pickerMillisToDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC).toLocalDate()

/**
 * A date field that opens a calendar when tapped instead of taking typed text.
 * [allowed] limits which days can be picked; [clearable] adds a Clear button for optional dates.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    value: LocalDate?,
    onChange: (LocalDate?) -> Unit,
    allowed: (LocalDate) -> Boolean = { true },
    clearable: Boolean = false,
    initialShown: LocalDate = LocalDate.now(),
    modifier: Modifier = Modifier.fillMaxWidth(),
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val taps = remember { MutableInteractionSource() }
    LaunchedEffect(taps) {
        taps.interactions.collect { if (it is PressInteraction.Release) open = true }
    }
    OutlinedTextField(
        value = value?.let { date(it) } ?: "", onValueChange = {}, readOnly = true,
        label = { Text(label) }, placeholder = { Text("Tap to choose") }, singleLine = true,
        interactionSource = taps, modifier = modifier.padding(vertical = 2.dp),
    )
    if (!open) return

    val state = rememberDatePickerState(
        initialSelectedDateMillis = value?.toPickerMillis(),
        initialDisplayedMonthMillis = (value ?: initialShown).toPickerMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = allowed(pickerMillisToDate(utcTimeMillis))
        },
    )
    DatePickerDialog(
        onDismissRequest = { open = false },
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { state.selectedDateMillis?.let { onChange(pickerMillisToDate(it)) }; open = false },
            ) { Text("OK") }
        },
        dismissButton = {
            if (clearable && value != null) TextButton(onClick = { onChange(null); open = false }) { Text("Clear") }
            TextButton(onClick = { open = false }) { Text("Cancel") }
        },
    ) {
        DatePicker(state = state)
    }
}
