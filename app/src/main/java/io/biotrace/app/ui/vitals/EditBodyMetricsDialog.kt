package io.biotrace.app.ui.vitals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.biotrace.app.ui.theme.BioTraceTokens
import io.biotrace.app.ui.theme.CoralAlertPrimary
import io.biotrace.app.ui.theme.DividerSubtle
import io.biotrace.app.ui.theme.PureWhite
import io.biotrace.app.ui.theme.TextPrimary
import io.biotrace.app.ui.theme.TextSecondary
import io.biotrace.app.ui.theme.TextWhite
import io.biotrace.app.ui.theme.VitalTealPrimary
import java.util.Locale

@Composable
fun EditBodyMetricsDialog(
    initialWeightKg: Double?,
    initialHeightCm: Double?,
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (weightKg: Double?, heightCm: Double?) -> Unit
) {
    var weightText by remember(initialWeightKg) {
        mutableStateOf(initialWeightKg?.let { String.format(Locale.US, "%.1f", it) }.orEmpty())
    }
    var heightText by remember(initialHeightCm) {
        mutableStateOf(initialHeightCm?.let {
            if (it % 1.0 == 0.0) it.toInt().toString() else String.format(Locale.US, "%.1f", it)
        }.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = VitalTealPrimary,
        unfocusedBorderColor = DividerSubtle,
        focusedLabelColor = VitalTealPrimary,
        unfocusedLabelColor = TextSecondary,
        cursorColor = VitalTealPrimary,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary
    )

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = PureWhite,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = "Weight & Height",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = TextPrimary
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = weightText,
                    onValueChange = {
                        weightText = it
                        validationError = null
                    },
                    label = { Text("Weight (kg)") },
                    placeholder = { Text("e.g. 70.5") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = heightText,
                    onValueChange = {
                        heightText = it
                        validationError = null
                    },
                    label = { Text("Height (cm)") },
                    placeholder = { Text("e.g. 175") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                val displayError = validationError ?: errorMessage
                if (displayError != null) {
                    Text(
                        text = displayError,
                        fontSize = 12.sp,
                        color = CoralAlertPrimary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedWeight = weightText.trim()
                    val trimmedHeight = heightText.trim()

                    val parsedWeight = if (trimmedWeight.isEmpty()) {
                        null
                    } else {
                        trimmedWeight.toDoubleOrNull()?.takeIf { it in 20.0..400.0 }
                            ?: run {
                                validationError = "Enter weight between 20 and 400 kg"
                                return@Button
                            }
                    }

                    val parsedHeight = if (trimmedHeight.isEmpty()) {
                        null
                    } else {
                        trimmedHeight.toDoubleOrNull()?.takeIf { it in 50.0..275.0 }
                            ?: run {
                                validationError = "Enter height between 50 and 275 cm"
                                return@Button
                            }
                    }

                    if (parsedWeight == null && parsedHeight == null) {
                        validationError = "Enter weight or height"
                        return@Button
                    }

                    onSave(parsedWeight, parsedHeight)
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = VitalTealPrimary,
                    contentColor = TextWhite
                ),
                shape = BioTraceTokens.PillShape
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = TextWhite
                    )
                } else {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving
            ) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
