package com.example.granularreport.ui.screens

import com.example.granularreport.ui.components.DesignTokens
import com.example.granularreport.ui.components.IconAction
import com.example.granularreport.ui.components.AppIcons
import androidx.compose.material3.Icon
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.AppLanguage
import com.example.granularreport.LocaleManager
import com.example.granularreport.R
import com.example.granularreport.findActivity
import com.example.granularreport.ui.theme.*

@Composable
fun SettingsScreen(
    onShowOnboarding: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    val currentLanguage = LocaleManager.currentLanguage(context)
    val packageInfo = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
    }
    val versionName = packageInfo?.versionName ?: "1.0.0"

    Column(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        // Header
        Row(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconAction(AppIcons.Back, stringResource(R.string.btn_back), tint = TextPrimary, onClick = onBack)
            Text(
                stringResource(R.string.settings_title),
                color = TextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }

        // Language Section
        SettingsSection(stringResource(R.string.settings_language)) {
            AppLanguage.values().forEach { language ->
                val selected = language == currentLanguage
                val label = when (language) {
                    AppLanguage.SYSTEM -> stringResource(R.string.lang_system)
                    AppLanguage.ENGLISH -> "English"
                    AppLanguage.TURKISH -> "Türkçe"
                }
                SettingsRadioItem(
                    label = label,
                    selected = selected,
                    onClick = {
                        if (!selected) {
                            LocaleManager.persistTag(context, language.tag)
                            context.findActivity()?.recreate()
                        }
                    }
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // About
        SettingsSection(stringResource(R.string.settings_about)) {
            SettingsInfoItem(
                label = stringResource(R.string.settings_version),
                value = versionName
            )
        }

        Spacer(Modifier.height(8.dp))

        SettingsSection(stringResource(R.string.settings_help_section)) {
            SettingsActionItem(stringResource(R.string.settings_help), stringResource(R.string.settings_help_desc), onShowOnboarding)
            SettingsActionItem(stringResource(R.string.settings_feedback), stringResource(R.string.settings_feedback_desc)) { sendFeedbackEmail(context) }
            SettingsActionItem(stringResource(R.string.settings_privacy), "") { showPrivacyPolicy = true }
        }
    }

    if (showPrivacyPolicy) {
        AlertDialog(
            onDismissRequest = { showPrivacyPolicy = false },
            title = { Text(stringResource(R.string.privacy_policy_title), color = AccentBright, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.privacy_policy_content), color = TextPrimary, fontSize = 16.sp, lineHeight = 22.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyPolicy = false }) {
                    Text(stringResource(R.string.privacy_policy_ok), color = Accent)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(12.dp)
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(DesignTokens.radiusLarge)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(
                title,
                color = TextMuted,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            content()
        }
    }
}

@Composable
private fun SettingsRadioItem(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = if (selected) AccentBright else TextSecondary,
            fontSize = 16.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            Icon(AppIcons.Check, null, Modifier.size(20.dp), tint = Accent)
        }
    }
}

@Composable
private fun SettingsInfoItem(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextPrimary, fontSize = 16.sp)
        Text(
            value,
            color = TextMuted,
            fontSize = 16.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 200.dp)
        )
    }
}

@Composable
private fun SettingsActionItem(label: String, description: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 13.dp)
    ) {
        Text(
            label,
            color = TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
        if (description.isNotBlank()) {
            Text(
                description,
                color = TextMuted,
                fontSize = 14.sp
            )
        }
    }
}

private fun sendFeedbackEmail(context: Context) {
    val intent = Intent(Intent.ACTION_SENDTO).apply {
        data = Uri.parse("mailto:granulab.app@gmail.com")
        putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.settings_feedback_subject))
    }
    if (intent.resolveActivity(context.packageManager) != null) {
        context.startActivity(intent)
    } else {
        Toast.makeText(context, context.getString(R.string.settings_no_email_app), Toast.LENGTH_SHORT).show()
    }
}
