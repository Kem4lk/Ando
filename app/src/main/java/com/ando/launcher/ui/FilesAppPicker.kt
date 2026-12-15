package com.ando.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.ando.launcher.data.FilesApp
import com.ando.launcher.ui.theme.AndoCard
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary

/** "Dosyaları hangi uygulamayla açalım?": the file managers on the phone, and "Hep bununla aç". */
@Composable
fun FilesAppPicker() {
    val asking by FilesApp.asking.collectAsState()
    if (!asking) return
    val context = LocalContext.current
    val pm = context.packageManager
    val apps = remember {
        FilesApp.candidates(context).map { pkg ->
            val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
            Triple(
                pkg,
                info?.let { pm.getApplicationLabel(it).toString() } ?: pkg,
                runCatching { pm.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull(),
            )
        }
    }
    var always by remember { mutableStateOf(true) }
    val current = remember { FilesApp.saved(context) }
    AlertDialog(
        onDismissRequest = { FilesApp.asking.value = false },
        containerColor = AndoCard,
        title = { Text("Dosyaları hangi uygulamayla açalım?", style = MaterialTheme.typography.titleMedium, color = AndoTextPrimary) },
        text = {
            Column {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    apps.forEach { (pkg, label, icon) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    FilesApp.asking.value = false
                                    FilesApp.save(context, if (always) pkg else null)
                                    FilesApp.launch(context, pkg)
                                }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                        ) {
                            if (icon != null) Image(icon, contentDescription = null, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)))
                            Text(
                                if (pkg == current) "$label · şu an" else label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = AndoTextPrimary,
                                modifier = Modifier.padding(start = 14.dp),
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { always = !always }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    Icon(if (always) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, contentDescription = null, tint = AndoTextPrimary, modifier = Modifier.size(22.dp))
                    Column(Modifier.padding(start = 12.dp)) {
                        Text("Hep bununla aç", style = MaterialTheme.typography.bodyMedium, color = AndoTextPrimary)
                        Text("Değiştirmek için Dosyalar tuşuna basılı tut", style = MaterialTheme.typography.labelMedium, color = AndoTextSecondary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { FilesApp.asking.value = false }) { Text("Vazgeç", color = AndoTextPrimary) }
        },
    )
}
