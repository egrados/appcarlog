package com.egrados.carlog.ui.vehicles

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.egrados.carlog.R
import com.egrados.carlog.domain.model.MileageResult
import com.egrados.carlog.util.Formatters
import kotlinx.coroutines.launch

/** Texto del error de una lectura de kilometraje rechazada. */
@Composable
fun kmErrorText(result: MileageResult): String = when (result) {
    is MileageResult.TooLow -> stringResource(R.string.km_error_too_low, Formatters.km(result.minKm))
    is MileageResult.TooHigh -> stringResource(R.string.km_error_too_high, Formatters.km(result.maxKm))
    MileageResult.NotEditable -> stringResource(R.string.km_reading_from_maintenance)
    else -> stringResource(R.string.km_error_invalid)
}

/**
 * Diálogo para ingresar un kilometraje. [onConfirm] devuelve el resultado del guardado: si no es
 * [MileageResult.Saved], el diálogo sigue abierto y muestra el error.
 */
@Composable
fun KmInputDialog(
    title: String,
    initialKm: Int?,
    onDismiss: () -> Unit,
    onConfirm: suspend (Int) -> MileageResult,
    onDelete: (() -> Unit)? = null,
) {
    // El valor actual llega seleccionado y con el teclado abierto: para actualizar basta con escribir.
    val initialText = initialKm?.toString().orEmpty()
    var field by remember { mutableStateOf(TextFieldValue(initialText, selection = TextRange(0, initialText.length))) }
    var error by remember { mutableStateOf<MileageResult?>(null) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = field,
                    onValueChange = { input ->
                        field = input.copy(text = input.text.filter(Char::isDigit).take(7))
                        error = null
                    },
                    label = { Text(stringResource(R.string.km_field_label)) },
                    singleLine = true,
                    isError = error != null,
                    supportingText = { error?.let { Text(kmErrorText(it)) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.focusRequester(focusRequester),
                )
                Text(
                    text = stringResource(R.string.km_dialog_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                onDelete?.let {
                    TextButton(onClick = it) {
                        Text(stringResource(R.string.km_reading_delete_action), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy,
                onClick = {
                    val km = field.text.toIntOrNull()
                    if (km == null) {
                        error = MileageResult.Invalid
                        return@TextButton
                    }
                    scope.launch {
                        busy = true
                        val result = onConfirm(km)
                        busy = false
                        if (result == MileageResult.Saved) onDismiss() else error = result
                    }
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
