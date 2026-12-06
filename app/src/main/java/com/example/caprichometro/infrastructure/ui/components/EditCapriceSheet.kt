package com.example.caprichometro.infrastructure.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.caprichometro.R
import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceCategory
import com.example.caprichometro.domain.model.CapricePrice

private val SheetBg = Color(0xFF141416)
private val CardBg = Color(0xFF1C1C1E)
private val LimeAccent = Color(0xFFB4F000)
private val TextSecondary = Color(0xFFAEAEB2)
private val DangerRed = Color(0xFFFF5252)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditCapriceSheet(
    caprice: Caprice,
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (newType: String, newQuestion: String, newAnswer1: String, newAnswer2: String, newPrice: Double?) -> Unit
) {
    var selectedCategory by remember(caprice.id) {
        mutableStateOf(CapriceCategory.fromRawType(caprice.type))
    }
    var question by remember(caprice.id) { mutableStateOf(caprice.question) }
    var answer1 by remember(caprice.id) { mutableStateOf(caprice.answer1) }
    var answer2 by remember(caprice.id) { mutableStateOf(caprice.answer2) }
    var priceText by remember(caprice.id) {
        mutableStateOf(
            caprice.price?.let { if (it % 1.0 == 0.0) it.toLong().toString() else it.toString() } ?: ""
        )
    }
    var localError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        containerColor = SheetBg,
        dragHandle = { BottomSheetDefaults.DragHandle(width = 48.dp, color = Color(0xFF787880)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.poll_edit_sheet_title),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CapriceCategory.entries.forEach { category ->
                    val isSelected = selectedCategory == category
                    val labelRes = when (category) {
                        CapriceCategory.COMPRA -> R.string.create_type_compra_chip
                        CapriceCategory.PLAN -> R.string.create_type_plan_chip
                        CapriceCategory.ROPA -> R.string.type_ropa
                        CapriceCategory.TECNOLOGIA -> R.string.type_tecnologia
                        CapriceCategory.COMIDA -> R.string.type_comida
                        CapriceCategory.VIAJES -> R.string.type_viajes
                        CapriceCategory.OTRO -> R.string.type_otro
                    }
                    Button(
                        onClick = { selectedCategory = category },
                        enabled = !isSaving,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 42.dp)
                            .semantics {
                                role = Role.RadioButton
                                selected = isSelected
                            },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) LimeAccent else CardBg,
                            contentColor = if (isSelected) Color.Black else Color.White
                        )
                    ) {
                        Text(text = stringResource(labelRes), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }

            OutlinedTextField(
                value = question,
                onValueChange = { if (it.length <= 200) question = it },
                label = { Text(stringResource(R.string.create_question_label), color = TextSecondary) },
                enabled = !isSaving,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeAccent,
                    unfocusedBorderColor = Color(0xFF65656E),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = answer1,
                onValueChange = { if (it.length <= 60) answer1 = it },
                label = { Text(stringResource(R.string.create_option_a_label), color = TextSecondary) },
                singleLine = true,
                enabled = !isSaving,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeAccent,
                    unfocusedBorderColor = Color(0xFF65656E),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = answer2,
                onValueChange = { if (it.length <= 60) answer2 = it },
                label = { Text(stringResource(R.string.create_option_b_label), color = TextSecondary) },
                singleLine = true,
                enabled = !isSaving,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeAccent,
                    unfocusedBorderColor = Color(0xFF65656E),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                label = { Text(stringResource(R.string.create_price_label), color = TextSecondary) },
                singleLine = true,
                enabled = !isSaving,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeAccent,
                    unfocusedBorderColor = Color(0xFF65656E),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            (localError ?: errorMessage)?.let { rawError ->
                Text(
                    text = localizedUiMessage(rawError),
                    color = DangerRed,
                    fontSize = 12.sp
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_cancel), color = TextSecondary)
                }
                Button(
                    onClick = {
                        val parsed = CapricePrice.parseOptional(priceText)
                        if (parsed.isFailure) {
                            localError = "Precio inválido"
                        } else {
                            localError = null
                            onSave(
                                selectedCategory.firestoreValue,
                                question,
                                answer1,
                                answer2,
                                parsed.getOrNull()
                            )
                        }
                    },
                    enabled = !isSaving && question.isNotBlank() && answer1.isNotBlank() && answer2.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LimeAccent,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.4f)
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                    } else {
                        Text(stringResource(R.string.poll_edit_save_button), fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
