package com.maamouriyati.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.maamouriyati.app.data.*

@Composable
fun ExpenseDialog(
    initial: Expense,
    stepId: Long?,
    onDismiss: () -> Unit,
    onSave: (Expense) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var amount by remember { mutableStateOf(if (initial.amountPiastres == 0L) "" else moneyPlain(initial.amountPiastres)) }
    var category by remember { mutableStateOf(initial.category) }
    var date by remember { mutableStateOf(if (initial.date.isBlank()) Today.value() else initial.date) }
    var method by remember { mutableStateOf(initial.method) }
    var payer by remember { mutableStateOf(initial.payer) }
    var paid by remember { mutableStateOf(initial.paid) }
    var notes by remember { mutableStateOf(initial.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id == 0L) "إضافة تكلفة" else "تعديل تكلفة") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                TField("اسم المصروف", name, { name = it })
                Spacer(Modifier.height(6.dp))
                TField("المبلغ (ج.م)", amount, { amount = it }, keyboardType = KeyboardType.Decimal)
                Spacer(Modifier.height(6.dp))
                DropdownField("التصنيف", EXPENSE_CATEGORIES, category, { category = it })
                Spacer(Modifier.height(6.dp))
                DateField("التاريخ", date, { date = it })
                Spacer(Modifier.height(6.dp))
                DropdownField("طريقة الدفع", PAY_METHODS, method, { method = it })
                Spacer(Modifier.height(6.dp))
                TField("اللي دفع", payer, { payer = it })
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = paid, onCheckedChange = { paid = it })
                    Spacer(Modifier.width(8.dp))
                    Text(if (paid) "مدفوع" else "مستحق (لسه ما اتدفعش)")
                }
                Spacer(Modifier.height(6.dp))
                TField("ملاحظات", notes, { notes = it }, singleLine = false, minLines = 2)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    initial.copy(
                        name = name.ifBlank { "مصروف" },
                        amountPiastres = parseMoney(amount),
                        category = category.ifBlank { CAT_OTHER },
                        date = date,
                        method = method,
                        payer = payer,
                        paid = paid,
                        notes = notes,
                        stepId = stepId ?: initial.stepId
                    )
                )
                onDismiss()
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun ActionDialog(title: String, onDismiss: () -> Unit, onSave: (String, String, String) -> Unit) {
    var t by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Today.value()) }
    var notes by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                TField("عنوان الإجراء", t, { t = it })
                Spacer(Modifier.height(6.dp))
                DateField("التاريخ", date, { date = it })
                Spacer(Modifier.height(6.dp))
                TField("ملاحظات", notes, { notes = it }, singleLine = false, minLines = 2)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (t.isNotBlank()) onSave(t, date, notes)
                onDismiss()
            }) { Text("إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun MoneyDialog(title: String, onDismiss: () -> Unit, onSave: (String, Long, String) -> Unit) {
    var t by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Today.value()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                TField("البيان", t, { t = it })
                Spacer(Modifier.height(6.dp))
                TField("المبلغ (ج.م)", amount, { amount = it }, keyboardType = KeyboardType.Decimal)
                Spacer(Modifier.height(6.dp))
                DateField("التاريخ", date, { date = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(t, parseMoney(amount), date)
                onDismiss()
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun TextInputDialog(title: String, label: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var v by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TField(label, v, { v = it }) },
        confirmButton = {
            TextButton(onClick = {
                if (v.isNotBlank()) onSave(v)
                onDismiss()
            }) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun PickDialog(title: String, options: List<String>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                options.forEach { o ->
                    Text(
                        o,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(o); onDismiss() }.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } }
    )
}
