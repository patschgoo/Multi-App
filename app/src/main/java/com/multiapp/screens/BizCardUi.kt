package com.multiapp.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.multiapp.data.scan.BizCard
import com.multiapp.ui.toast

/** What the scanner read from a business card (features 8B); every field can be corrected before saving. */
@Composable
fun BizCardDialog(info: BizCard.Info, onAgain: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember(info) { mutableStateOf(info.name) }
    var company by remember(info) { mutableStateOf(info.company) }
    var job by remember(info) { mutableStateOf(info.job) }
    var phones by remember(info) { mutableStateOf(info.phones.joinToString("\n")) }
    var mails by remember(info) { mutableStateOf(info.emails.joinToString("\n")) }
    var web by remember(info) { mutableStateOf(info.web) }
    var address by remember(info) { mutableStateOf(info.address) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Visitenkarte") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (info.empty) Text("Auf der Karte wurde wenig erkannt. Ergänze die Felder oder versuche es noch einmal.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 6.dp))
                @Composable fun F(label: String, v: String, multi: Boolean = false, set: (String) -> Unit) =
                    OutlinedTextField(v, set, Modifier.fillMaxWidth().padding(vertical = 3.dp), label = { Text(label) }, singleLine = !multi)
                F("Name", name) { name = it }
                F("Firma", company) { company = it }
                F("Position", job) { job = it }
                F("Telefon (eine pro Zeile)", phones, true) { phones = it }
                F("E-Mail (eine pro Zeile)", mails, true) { mails = it }
                F("Webseite", web) { web = it }
                F("Adresse", address) { address = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val i = BizCard.Info(name.trim(), company.trim(), job.trim(), phones.lines().map { it.trim() }.filter { it.isNotEmpty() },
                    mails.lines().map { it.trim() }.filter { it.isNotEmpty() }, web.trim(), address.trim())
                runCatching { ctx.startActivity(BizCard.intent(i)) }.onFailure { toast(ctx, "Keine Kontakte-App gefunden") }
                onDismiss()
            }) { Text("Als Kontakt speichern") }
        },
        dismissButton = { TextButton(onClick = onAgain) { Text("Noch einmal") } },
    )
}
