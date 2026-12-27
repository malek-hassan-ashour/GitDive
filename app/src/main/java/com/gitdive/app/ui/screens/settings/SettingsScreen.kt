package com.gitdive.app.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gitdive.app.AppContainer
import com.gitdive.app.data.local.AppLanguage
import com.gitdive.app.data.local.ThemeMode
import com.gitdive.app.ui.LocalAppStrings
import com.gitdive.app.ui.components.BackButton
import com.gitdive.app.ui.components.SectionHeader
import com.gitdive.app.ui.components.vmFactory
import kotlinx.coroutines.delay

@Composable
fun SettingsScreen(
    container: AppContainer,
    onBack: () -> Unit
) {
    val vm: SettingsViewModel = viewModel(factory = vmFactory { SettingsViewModel(container) })
    val settings by vm.settings.collectAsState()
    val tokenField by vm.tokenField.collectAsState()
    val cacheCount by vm.cacheCount.collectAsState()
    val savedTick by vm.savedTick.collectAsState()
    val strings = LocalAppStrings.current

    var tokenInvalid by remember { mutableStateOf(false) }
    var cacheCleared by remember { mutableStateOf(false) }

    LaunchedEffect(savedTick) {
        if (savedTick) {
            delay(1500)
            vm.savedTick.value = false
        }
    }
    LaunchedEffect(cacheCleared) {
        if (cacheCleared) {
            delay(1500)
            cacheCleared = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BackButton(onBack = onBack)
            Text(
                text = strings.settings,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        val current = settings

        /* --- language --- */
        SectionHeader(title = strings.language)
        SettingCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LanguageOption(
                    label = "العربية",
                    selected = current?.language == AppLanguage.ARABIC,
                    modifier = Modifier.weight(1f)
                ) { vm.setLanguage(AppLanguage.ARABIC) }
                LanguageOption(
                    label = "English",
                    selected = current?.language == AppLanguage.ENGLISH,
                    modifier = Modifier.weight(1f)
                ) { vm.setLanguage(AppLanguage.ENGLISH) }
            }
        }

        /* --- theme --- */
        SectionHeader(title = strings.theme)
        SettingCard {
            Column {
                ThemeOption(
                    title = strings.themeSystem,
                    icon = Icons.Rounded.Tune,
                    selected = current?.theme == ThemeMode.SYSTEM
                ) { vm.setTheme(ThemeMode.SYSTEM) }
                ThemeOption(
                    title = strings.themeLight,
                    icon = Icons.Rounded.LightMode,
                    selected = current?.theme == ThemeMode.LIGHT
                ) { vm.setTheme(ThemeMode.LIGHT) }
                ThemeOption(
                    title = strings.themeDark,
                    icon = Icons.Rounded.DarkMode,
                    selected = current?.theme == ThemeMode.DARK
                ) { vm.setTheme(ThemeMode.DARK) }
            }
        }

        /* --- token --- */
        SectionHeader(title = strings.tokenTitle)
        SettingCard {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = strings.tokenBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = tokenField,
                    onValueChange = {
                        tokenInvalid = false
                        vm.tokenField.value = it
                    },
                    placeholder = { Text(strings.tokenHint) },
                    leadingIcon = {
                        Icon(Icons.Rounded.VpnKey, contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                    isError = tokenInvalid,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                if (tokenInvalid) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = strings.tokenInvalid,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                Spacer(Modifier.height(10.dp))
                Surface(
                    modifier = Modifier.clickable {
                        val ok = vm.saveToken(vm.tokenField.value)
                        tokenInvalid = !ok
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = if (savedTick) strings.actionSaved else strings.actionSave,
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                    )
                }
            }
        }

        /* --- cache --- */
        SectionHeader(title = strings.cacheTitle)
        SettingCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${strings.apiCalls}: ${container.repository.callsThisHour()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (cacheCleared) {
                    Text(
                        text = strings.cacheCleared,
                        color = MaterialTheme.colorScheme.tertiary,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Surface(
                        modifier = Modifier.clickable {
                            vm.clearCache()
                            cacheCleared = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.height(0.dp))
                            Text(
                                text = " ${strings.clearCache}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        /* --- about --- */
        SectionHeader(title = strings.about)
        SettingCard {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 2.dp).size(18.dp)
                )
                Spacer(Modifier.height(4.dp))
                Column(modifier = Modifier.padding(start = 10.dp)) {
                    Text(
                        text = strings.aboutBody,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "${strings.version} 1.0.0",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        content()
    }
}

@Composable
private fun LanguageOption(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 9.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(
                    Icons.Rounded.Language,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.height(0.dp))
                Text("  ", style = MaterialTheme.typography.labelMedium)
            }
            Text(
                text = label,
                color = if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun ThemeOption(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "  $title",
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        RadioButton(selected = selected, onClick = onClick)
    }
}
