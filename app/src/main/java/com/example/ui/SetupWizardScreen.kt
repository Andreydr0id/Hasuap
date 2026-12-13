package com.example.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.ColorLens
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AuthManager
import com.example.data.HwidConfig
import com.example.data.LocalAppPrefs
import com.example.i18n.AppLanguage
import com.example.i18n.LocalStrings
import com.example.ui.theme.MonoTextStyle
import com.example.ui.theme.ThemeMode
import com.google.firebase.auth.FirebaseUser

private const val WIZARD_STEP_COUNT = 4

@Composable
fun SetupWizardScreen(
    user: FirebaseUser?,
    localPrefs: LocalAppPrefs,
    isRevisitMode: Boolean,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onUpdateHwid: ((HwidConfig) -> HwidConfig) -> Unit,
    onRegenerateHwid: () -> Unit,
    onAuthSuccess: () -> Unit,
    onSignOut: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentStep by rememberSaveable { mutableIntStateOf(0) }
    var hwidInput by remember(localPrefs.hwid.hwid) { mutableStateOf(localPrefs.hwid.hwid) }
    var copiedHwidFeedback by remember { mutableStateOf(false) }

    fun commitHwidInputIfChanged() {
        val sanitized = HwidConfig.sanitizeHeaderValue(hwidInput)
        if (sanitized.isNotBlank() && sanitized != localPrefs.hwid.hwid) {
            onUpdateHwid { it.copy(hwid = sanitized) }
        }
    }

    LaunchedEffect(copiedHwidFeedback) {
        if (copiedHwidFeedback) {
            kotlinx.coroutines.delay(1800L)
            copiedHwidFeedback = false
        }
    }

    BackHandler(enabled = currentStep > 0 || isRevisitMode) {
        if (currentStep == 2) commitHwidInputIfChanged()
        if (currentStep > 0) {
            currentStep -= 1
        } else if (isRevisitMode) {
            onFinish()
        }
    }

    val primaryGlow = MaterialTheme.colorScheme.primary
    val tertiaryGlow = MaterialTheme.colorScheme.tertiary
    val backgroundColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        // Subtle atmospheric gradient behind header
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryGlow.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                    radius = size.maxDimension * 0.55f
                ),
                center = Offset(size.width * 0.85f, size.height * 0.08f),
                radius = size.maxDimension * 0.55f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        tertiaryGlow.copy(alpha = 0.10f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.12f, size.height * 0.22f),
                    radius = size.maxDimension * 0.45f
                ),
                center = Offset(size.width * 0.12f, size.height * 0.22f),
                radius = size.maxDimension * 0.45f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 580.dp)
        ) {
            // Top bar: Brand + Skip/Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_hasuap_app_icon),
                        contentDescription = "Hasuap",
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Column {
                        Text(
                            text = "Hasuap",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = strings.wizardWelcomeBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                TextButton(
                    onClick = {
                        if (currentStep == 2) commitHwidInputIfChanged()
                        onFinish()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("wizard_skip_button")
                ) {
                    Text(if (isRevisitMode) strings.wizardClose else strings.wizardSkip)
                }
            }

            // Segmented Step Progress + Step Pills
            WizardStepProgressHeader(
                currentStep = currentStep,
                stepCount = WIZARD_STEP_COUNT,
                stepCounterText = String.format(strings.wizardStepCounter, currentStep + 1, WIZARD_STEP_COUNT),
                onStepClick = { target ->
                    if (currentStep == 2 && target != 2) commitHwidInputIfChanged()
                    currentStep = target
                },
                modifier = Modifier.padding(horizontal = 20.dp)
            )

            Spacer(Modifier.height(12.dp))

            // Animated Step Body
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    val forward = targetState >= initialState
                    (fadeIn(animationSpec = tween(220)) + slideInHorizontally(
                        animationSpec = tween(240),
                        initialOffsetX = { width -> if (forward) width / 6 else -width / 6 }
                    )) togetherWith (fadeOut(animationSpec = tween(160)) + slideOutHorizontally(
                        animationSpec = tween(200),
                        targetOffsetX = { width -> if (forward) -width / 6 else width / 6 }
                    ))
                },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                label = "wizard_step_content"
            ) { step ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (step) {
                        0 -> WizardLanguageStep(
                            selectedLanguage = localPrefs.language,
                            onSelectLanguage = onLanguageChange
                        )

                        1 -> WizardThemeStep(
                            selectedTheme = localPrefs.themeMode,
                            dynamicColor = localPrefs.dynamicColor,
                            onSelectTheme = onThemeModeChange,
                            onDynamicColorChange = onDynamicColorChange
                        )

                        2 -> WizardHwidStep(
                            hwidConfig = localPrefs.hwid,
                            hwidInput = hwidInput,
                            copiedHwidFeedback = copiedHwidFeedback,
                            onHwidInputChange = { raw ->
                                hwidInput = raw.take(128)
                            },
                            onToggleEnabled = { enabled ->
                                val clean = HwidConfig.sanitizeHeaderValue(hwidInput)
                                onUpdateHwid {
                                    it.copy(
                                        enabled = enabled,
                                        hwid = clean.ifBlank { it.hwid }
                                    )
                                }
                            },
                            onToggleDeviceInfo = { send ->
                                onUpdateHwid { it.copy(sendDeviceInfo = send) }
                            },
                            onToggleLocale = { send ->
                                onUpdateHwid { it.copy(sendLocale = send) }
                            },
                            onCopyHwid = {
                                val clean = HwidConfig.sanitizeHeaderValue(hwidInput)
                                if (clean.isNotBlank()) {
                                    clipboard.setText(AnnotatedString(clean))
                                    copiedHwidFeedback = true
                                }
                            },
                            onRegenerateHwid = onRegenerateHwid
                        )

                        3 -> WizardAccountStep(
                            user = user,
                            credentialManager = credentialManager,
                            onAuthSuccess = onAuthSuccess,
                            onSignOut = onSignOut
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }

            // Bottom Navigation Bar
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (currentStep > 0) {
                            OutlinedButton(
                                onClick = {
                                    if (currentStep == 2) commitHwidInputIfChanged()
                                    currentStep -= 1
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 50.dp)
                                    .testTag("wizard_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = strings.wizardBack,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        val isLastStep = currentStep == WIZARD_STEP_COUNT - 1
                        Button(
                            onClick = {
                                if (currentStep == 2) commitHwidInputIfChanged()
                                if (!isLastStep) {
                                    currentStep += 1
                                } else {
                                    onFinish()
                                }
                            },
                            modifier = Modifier
                                .weight(if (currentStep > 0) 1.4f else 1f)
                                .heightIn(min = 50.dp)
                                .testTag(if (isLastStep) "wizard_finish_button" else "wizard_next_button")
                        ) {
                            val primaryLabel = when {
                                !isLastStep -> strings.wizardNext
                                user != null -> strings.wizardAccountFinishSignedIn
                                isRevisitMode -> strings.wizardFinish
                                else -> strings.wizardAccountContinueLocal
                            }
                            Text(
                                text = primaryLabel,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!isLastStep) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            } else {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardStepProgressHeader(
    currentStep: Int,
    stepCount: Int,
    stepCounterText: String,
    onStepClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val stepIcons = listOf(
        Icons.Outlined.Language,
        Icons.Outlined.Palette,
        Icons.Outlined.Fingerprint,
        Icons.Outlined.CloudDone
    )
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stepCounterText,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                stepIcons.forEachIndexed { idx, icon ->
                    val isCurrent = idx == currentStep
                    val isDone = idx < currentStep
                    val bg by animateColorAsState(
                        targetValue = when {
                            isCurrent -> MaterialTheme.colorScheme.primary
                            isDone -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        },
                        label = "step_dot_bg_$idx"
                    )
                    val tint by animateColorAsState(
                        targetValue = when {
                            isCurrent -> MaterialTheme.colorScheme.onPrimary
                            isDone -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        label = "step_dot_tint_$idx"
                    )
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(bg)
                            .clickable { onStepClick(idx) }
                            .testTag("wizard_step_pill_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isDone) Icons.Rounded.Check else icon,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(stepCount) { idx ->
                val active = idx <= currentStep
                val barColor by animateColorAsState(
                    targetValue = if (active) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    label = "step_bar_$idx"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(barColor)
                )
            }
        }
    }
}

@Composable
private fun WizardStepIntroHeader(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(26.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WizardLanguageStep(
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit
) {
    val strings = LocalStrings.current

    WizardStepIntroHeader(
        icon = Icons.Outlined.Language,
        title = strings.wizardLangTitle,
        subtitle = strings.wizardLangSubtitle
    )

    val options = listOf(
        Triple(AppLanguage.RU, "RU", strings.wizardLangRuDesc),
        Triple(AppLanguage.EN, "EN", strings.wizardLangEnDesc)
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        options.forEach { (lang, badge, desc) ->
            val selected = selectedLanguage == lang
            val containerColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                label = "lang_card_bg_${lang.code}"
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                },
                label = "lang_card_border_${lang.code}"
            )

            Surface(
                onClick = { onSelectLanguage(lang) },
                shape = RoundedCornerShape(22.dp),
                color = containerColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(22.dp)
                    )
                    .testTag("wizard_lang_${lang.code}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = lang.nativeName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = strings.wizardSelectedBadge,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WizardThemeStep(
    selectedTheme: ThemeMode,
    dynamicColor: Boolean,
    onSelectTheme: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit
) {
    val strings = LocalStrings.current

    WizardStepIntroHeader(
        icon = Icons.Outlined.Palette,
        title = strings.wizardThemeTitle,
        subtitle = strings.wizardThemeSubtitle
    )

    val themes = listOf(
        Triple(ThemeMode.SYSTEM, strings.themeSystem, strings.wizardThemeSystemDesc),
        Triple(ThemeMode.LIGHT, strings.themeLight, strings.wizardThemeLightDesc),
        Triple(ThemeMode.DARK, strings.themeDark, strings.wizardThemeDarkDesc)
    )

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        themes.forEach { (mode, title, desc) ->
            val selected = selectedTheme == mode
            val containerColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                label = "theme_card_bg_${mode.key}"
            )
            val borderColor by animateColorAsState(
                targetValue = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                },
                label = "theme_card_border_${mode.key}"
            )

            Surface(
                onClick = { onSelectTheme(mode) },
                shape = RoundedCornerShape(22.dp),
                color = containerColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = borderColor,
                        shape = RoundedCornerShape(22.dp)
                    )
                    .testTag("wizard_theme_${mode.key}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ThemeModeMiniPreview(
                        mode = mode,
                        accentColor = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(width = 58.dp, height = 46.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = when (mode) {
                                    ThemeMode.SYSTEM -> Icons.Rounded.PhoneAndroid
                                    ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                    ThemeMode.DARK -> Icons.Rounded.DarkMode
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = strings.wizardSelectedBadge,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDynamicColorChange(!dynamicColor) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsIconBadge(
                        icon = Icons.Outlined.ColorLens,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.dynamicColorLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = strings.dynamicColorDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = dynamicColor,
                        onCheckedChange = onDynamicColorChange,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("wizard_dynamic_color_switch")
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemeModeMiniPreview(
    mode: ThemeMode,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val lightBg = Color(0xFFF6F7FB)
    val lightCard = Color(0xFFFFFFFF)
    val darkBg = Color(0xFF12151C)
    val darkCard = Color(0xFF1F2430)

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(12.dp)
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (mode) {
                ThemeMode.LIGHT -> {
                    drawRect(lightBg)
                    drawRoundRect(
                        color = lightCard,
                        topLeft = Offset(size.width * 0.14f, size.height * 0.22f),
                        size = size.copy(width = size.width * 0.72f, height = size.height * 0.56f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
                    )
                    drawCircle(
                        color = accentColor,
                        radius = size.minDimension * 0.16f,
                        center = Offset(size.width * 0.34f, size.height * 0.5f)
                    )
                }
                ThemeMode.DARK -> {
                    drawRect(darkBg)
                    drawRoundRect(
                        color = darkCard,
                        topLeft = Offset(size.width * 0.14f, size.height * 0.22f),
                        size = size.copy(width = size.width * 0.72f, height = size.height * 0.56f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f)
                    )
                    drawCircle(
                        color = accentColor,
                        radius = size.minDimension * 0.16f,
                        center = Offset(size.width * 0.34f, size.height * 0.5f)
                    )
                }
                ThemeMode.SYSTEM -> {
                    drawRect(lightBg)
                    val darkHalf = Path().apply {
                        moveTo(size.width, 0f)
                        lineTo(size.width, size.height)
                        lineTo(0f, size.height)
                        close()
                    }
                    drawPath(darkHalf, color = darkBg)
                    drawCircle(
                        color = accentColor,
                        radius = size.minDimension * 0.18f,
                        center = Offset(size.width * 0.5f, size.height * 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
private fun WizardHwidStep(
    hwidConfig: HwidConfig,
    hwidInput: String,
    copiedHwidFeedback: Boolean,
    onHwidInputChange: (String) -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onToggleDeviceInfo: (Boolean) -> Unit,
    onToggleLocale: (Boolean) -> Unit,
    onCopyHwid: () -> Unit,
    onRegenerateHwid: () -> Unit
) {
    val strings = LocalStrings.current
    val draft = remember(hwidConfig, hwidInput) {
        hwidConfig.copy(hwid = hwidInput)
    }
    val headersText = remember(draft) {
        draft.buildHeadersMap().entries.joinToString("\n") { (k, v) -> "$k: $v" }
    }

    WizardStepIntroHeader(
        icon = Icons.Outlined.Fingerprint,
        title = strings.wizardHwidTitle,
        subtitle = strings.wizardHwidSubtitle
    )

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleEnabled(!hwidConfig.enabled) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = strings.hwidEnableTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = strings.wizardHwidSkipNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = hwidConfig.enabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("wizard_hwid_switch")
                )
            }

            OutlinedTextField(
                value = hwidInput,
                onValueChange = onHwidInputChange,
                label = { Text(strings.hwidValueLabel) },
                singleLine = true,
                textStyle = MonoTextStyle,
                trailingIcon = {
                    IconButton(
                        onClick = onCopyHwid,
                        modifier = Modifier.testTag("wizard_hwid_copy")
                    ) {
                        Icon(
                            imageVector = if (copiedHwidFeedback) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
                            contentDescription = strings.copy,
                            tint = if (copiedHwidFeedback) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wizard_hwid_input")
            )

            FilledTonalButton(
                onClick = onRegenerateHwid,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.testTag("wizard_hwid_regenerate")
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.hwidRegenerate, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }

            if (hwidConfig.enabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleDeviceInfo(!hwidConfig.sendDeviceInfo) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = strings.hwidSendDeviceInfo,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = strings.hwidSendDeviceInfoDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = hwidConfig.sendDeviceInfo,
                        onCheckedChange = onToggleDeviceInfo,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("wizard_hwid_device_info_switch")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleLocale(!hwidConfig.sendLocale) },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = strings.hwidSendLocale,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                        )
                        Text(
                            text = strings.hwidSendLocaleDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = hwidConfig.sendLocale,
                        onCheckedChange = onToggleLocale,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("wizard_hwid_locale_switch")
                    )
                }
            }
        }
    }

    // Header preview
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = strings.wizardHwidPreviewHint,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = headersText,
                style = MonoTextStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Outlined.PrivacyTip,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = strings.hwidPrivacyNote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun WizardAccountStep(
    user: FirebaseUser?,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    WizardStepIntroHeader(
        icon = if (user != null) Icons.Outlined.CloudDone else Icons.Outlined.Smartphone,
        title = strings.wizardAccountTitle,
        subtitle = strings.wizardAccountSubtitle
    )

    if (user != null) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(22.dp)
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (user.photoUrl != null) {
                        AsyncImage(
                            model = user.photoUrl,
                            contentDescription = user.displayName,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = (user.displayName?.firstOrNull()
                                    ?: user.email?.firstOrNull() ?: 'H').uppercase(),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = user.displayName?.ifBlank { null } ?: "Google Account",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!user.email.isNullOrBlank()) {
                            Text(
                                text = user.email.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Outlined.CloudDone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = strings.wizardAccountSignedInReady,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("wizard_sign_out_button")
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(strings.signOut, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    } else {
        // Cloud Sync option
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsIconBadge(
                        icon = Icons.Outlined.CloudDone,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = strings.wizardAccountCloudTitle,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = strings.wizardAccountCloudDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (authError != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = authError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                FilledTonalButton(
                    onClick = {
                        authError = null
                        isSigningIn = true
                        AuthManager.onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            scope = scope,
                            missingConfigMessage = strings.authErrorMissingConfig,
                            onAuthSuccess = {
                                isSigningIn = false
                                onAuthSuccess()
                            },
                            onAuthError = { msg ->
                                isSigningIn = false
                                authError = msg
                            },
                            onAuthCancelled = {
                                isSigningIn = false
                            }
                        )
                    },
                    enabled = !isSigningIn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("wizard_google_signin_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(strings.authSigningIn, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    } else {
                        Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(strings.authSignInGoogle, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Local mode reassurance card (active default when signed out)
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.5.dp,
                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(22.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SettingsIconBadge(
                    icon = Icons.Outlined.Smartphone,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = strings.wizardAccountLocalTitle,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = strings.wizardAccountLocalDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = strings.wizardSelectedBadge,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
