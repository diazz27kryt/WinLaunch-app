/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ui.screens.content

import android.os.Build
import kotlinx.coroutines.delay
import android.content.Context
import android.app.ActivityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.movtery.guide.guideNode
import com.movtery.zalithlauncher.BuildConfig
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.game.version.installed.Version
import com.movtery.zalithlauncher.game.version.installed.VersionsManager
import com.movtery.zalithlauncher.setting.GameSettings
import com.movtery.zalithlauncher.ui.base.BaseScreen
import com.movtery.zalithlauncher.ui.components.animated
import com.movtery.zalithlauncher.ui.components.rememberAnimatedContext
import com.movtery.zalithlauncher.ui.guide.GuideKeys
import com.movtery.zalithlauncher.ui.screens.NestedNavKey
import com.movtery.zalithlauncher.ui.screens.NormalNavKey
import com.movtery.zalithlauncher.ui.screens.TitledNavKey
import com.movtery.zalithlauncher.ui.screens.content.elements.CommonVersionInfoLayout
import com.movtery.zalithlauncher.ui.screens.content.elements.PlayerFace
import com.movtery.zalithlauncher.ui.screens.content.elements.VersionIconImage
import com.movtery.zalithlauncher.ui.theme.GlassCard
import com.movtery.zalithlauncher.ui.theme.GlassCardShape
import com.movtery.zalithlauncher.ui.theme.GlassPillShape
import com.movtery.zalithlauncher.ui.theme.WinLaunchGreen
import com.movtery.zalithlauncher.ui.theme.glass
import com.movtery.zalithlauncher.ui.theme.glassBorder
import com.movtery.zalithlauncher.viewmodel.ScreenBackStackViewModel

/**
 * Главный экран WinLaunch: карточка запуска, баннер и нижний ряд блоков.
 */
@Composable
fun LauncherScreen(
    backStackViewModel: ScreenBackStackViewModel,
    navigateToVersions: (Version) -> Unit,
    onLaunchGame: (Version?) -> Unit,
    @Suppress("UNUSED_PARAMETER") onQuickPlayServer: (Version?, String) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenLink: (String) -> Unit,
    startGuideOnce: (GuideKeys.Keys) -> Unit,
) {
    LaunchedEffect(Unit) {
        startGuideOnce(GuideKeys.Main)
    }

    val toAccountManageScreen: () -> Unit = {
        backStackViewModel.mainScreen.navigateTo(
            screenKey = NormalNavKey.AccountManager(FirstLoginMenu.NONE)
        )
    }
    val toVersionManageScreen: () -> Unit = {
        backStackViewModel.mainScreen.removeAndNavigateTo(
            remove = NestedNavKey.VersionSettings::class,
            screenKey = NormalNavKey.VersionsManager
        )
    }
    val toVersionSettingsScreen: () -> Unit = {
        VersionsManager.currentVersion.value?.let(navigateToVersions)
    }
    val toDownload: (TitledNavKey) -> Unit = { target ->
        backStackViewModel.navigateToDownload(target)
    }

    BaseScreen(
        screenKey = NormalNavKey.LauncherMain,
        currentKey = backStackViewModel.mainScreen.currentKey
    ) { isVisible ->
        val ctx = rememberAnimatedContext(isVisible = isVisible)
        WinLaunchDashboard(
            modifier = Modifier
                .fillMaxSize()
                .animated(ctx)
                .padding(12.dp),
            onOpenVersions = toVersionManageScreen,
            onOpenVersionSettings = toVersionSettingsScreen,
            onLaunchGame = onLaunchGame,
        )
    }
}

/**
 * Главный экран WinLaunch по макету дизайнера: надпись, стеклянная карточка запуска
 * и чип с памятью и версией лаунчера в правом верхнем углу.
 */
@Composable
private fun WinLaunchDashboard(
    modifier: Modifier = Modifier,
    onOpenVersions: () -> Unit,
    onOpenVersionSettings: () -> Unit,
    onLaunchGame: (Version?) -> Unit,
) {
    val isRefreshing by VersionsManager.isRefreshing.collectAsStateWithLifecycle()
    val currentVersion by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    val versions by VersionsManager.versions.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = modifier) {
        // Надпись подстраивается под высоту экрана, чтобы карточка всегда помещалась.
        val wordmarkHeight = (maxHeight * 0.27f).coerceIn(52.dp, 108.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.wl_home_wordmark),
                contentDescription = "WinLaunch",
                modifier = Modifier.height(wordmarkHeight),
                contentScale = ContentScale.Fit,
                alignment = Alignment.CenterStart
            )

            val cardShape = RoundedCornerShape(26.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth(0.66f)
                    .widthIn(max = 470.dp)
                    .clip(cardShape)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.50f), Color.Black.copy(alpha = 0.72f))
                        )
                    )
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.22f))
                        ),
                        cardShape
                    )
                    .guideNode(
                        key = GuideKeys.Main.Step.CardDrag,
                        holeShape = cardShape
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = stringResource(R.string.home_tagline),
                    color = Color(0xFFF3F5F8),
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )

                var showVersions by remember { mutableStateOf(false) }
                Box(modifier = Modifier.fillMaxWidth()) {
                    GlassRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clickable {
                                if (versions.isEmpty()) onOpenVersions() else showVersions = true
                            },
                        shape = RoundedCornerShape(20.dp),
                        horizontalPadding = 10.dp
                    ) {
                        VersionIconImage(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            version = currentVersion,
                        )
                        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                            Text(
                                text = stringResource(R.string.home_minecraft_version),
                                color = Color(0xFFB9C0CB),
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                            Text(
                                text = currentVersion?.getVersionName()
                                    ?: stringResource(R.string.versions_manage_install_new),
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
                            contentDescription = null,
                            tint = Color(0xFFD5DAE2),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showVersions && versions.isNotEmpty(),
                        onDismissRequest = { showVersions = false }
                    ) {
                        versions.forEach { item ->
                            DropdownMenuItem(
                                text = {
                                    CommonVersionInfoLayout(
                                        version = item,
                                        iconSize = 26.dp
                                    )
                                },
                                onClick = {
                                    if (item != currentVersion) VersionsManager.saveVersion(item)
                                    showVersions = false
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.home_manage_versions)) },
                            onClick = {
                                showVersions = false
                                onOpenVersions()
                            }
                        )
                    }
                }

                GlassRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clickable(enabled = currentVersion != null, onClick = onOpenVersionSettings),
                    shape = RoundedCornerShape(18.dp),
                    horizontalPadding = 14.dp,
                    center = true
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_settings_filled),
                        contentDescription = null,
                        tint = Color(0xFFE6EAF0),
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        modifier = Modifier.padding(start = 10.dp),
                        text = stringResource(R.string.home_version_settings),
                        color = Color(0xFFE6EAF0),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                GlassRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clickable(enabled = !isRefreshing) {
                            if (currentVersion == null) onOpenVersions() else onLaunchGame(null)
                        },
                    shape = RoundedCornerShape(22.dp),
                    horizontalPadding = 14.dp,
                    center = true,
                    strong = true
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_play_arrow_filled),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                    Text(
                        modifier = Modifier.padding(start = 12.dp),
                        text = stringResource(R.string.home_play),
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        SystemChip(modifier = Modifier.align(Alignment.TopEnd))
    }
}

/** Стеклянная плашка: тёмный градиент и светлая рамка, как на макете. */
@Composable
private fun GlassRow(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape,
    horizontalPadding: androidx.compose.ui.unit.Dp,
    center: Boolean = false,
    strong: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    if (strong) listOf(Color.White.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.55f))
                    else listOf(Color.White.copy(alpha = 0.07f), Color.Black.copy(alpha = 0.45f))
                )
            )
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = if (strong) 0.55f else 0.30f), Color.White.copy(alpha = 0.10f))
                ),
                shape
            )
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (center) Arrangement.Center else Arrangement.spacedBy(8.dp),
        content = content
    )
}

/** Чип в правом верхнем углу: занятая / общая память устройства и версия лаунчера. */
@Composable
private fun SystemChip(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var usedGb by remember { mutableStateOf(0f) }
    var totalGb by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        while (true) {
            if (am != null) {
                val info = ActivityManager.MemoryInfo()
                am.getMemoryInfo(info)
                val gb = 1024f * 1024f * 1024f
                totalGb = info.totalMem / gb
                usedGb = (info.totalMem - info.availMem) / gb
            }
            delay(2000)
        }
    }
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Color.Black.copy(alpha = 0.50f))
            .border(1.dp, Color.White.copy(alpha = 0.22f), shape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_wl_memory),
            contentDescription = null,
            tint = Color(0xFFE6EAF0),
            modifier = Modifier.size(20.dp)
        )
        Column {
            Text(
                text = "%.1f / %.1f GB".format(usedGb, totalGb),
                color = Color(0xFFE6EAF0),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = stringResource(R.string.home_ram_label),
                color = Color(0xFFAEB6C2),
                fontSize = 8.sp,
                maxLines = 1
            )
        }
        Box(
            Modifier
                .height(22.dp)
                .width(1.dp)
                .background(Color.White.copy(alpha = 0.22f))
        )
        Icon(
            painter = painterResource(R.drawable.ic_box),
            contentDescription = null,
            tint = Color(0xFFE6EAF0),
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = "v${BuildConfig.VERSION_NAME}",
            color = Color(0xFFE6EAF0),
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun DashboardShortcut(
    icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(Color.White.copy(alpha = 0.055f))
            .border(1.dp, Color.White.copy(alpha = 0.075f), RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = Color(0xFFE2E8F0),
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            color = Color(0xFFCFD6E0),
            fontSize = 9.sp,
            lineHeight = 11.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DashboardMetric(
    name: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            color = Color(0xFF9BA6B5),
            fontSize = 9.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = value,
            color = Color(0xFFF1F3F6),
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Карточка запуска: статус, версия, аккаунт и кнопка «Играть».
 */
@Composable
private fun LaunchCard(
    onLaunchGame: (Version?) -> Unit,
    toAccountManageScreen: () -> Unit,
    toVersionManageScreen: () -> Unit,
    toVersionSettingsScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isRefreshing by VersionsManager.isRefreshing.collectAsStateWithLifecycle()
    val version by VersionsManager.currentVersion.collectAsStateWithLifecycle()
    val versions by VersionsManager.versions.collectAsStateWithLifecycle()
    val account by AccountsManager.currentAccountFlow.collectAsStateWithLifecycle()

    val currentVersion = version
    val isReady = !isRefreshing && currentVersion != null && currentVersion.isValid()

    GlassCard(
        modifier = modifier.guideNode(
            key = GuideKeys.Main.Step.CardDrag,
            holeShape = GlassCardShape,
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatusChip(
                text = when {
                    isRefreshing -> stringResource(R.string.home_status_refreshing)
                    currentVersion == null -> stringResource(R.string.versions_manage_no_versions)
                    !currentVersion.isValid() -> stringResource(R.string.home_status_invalid)
                    else -> stringResource(R.string.home_status_ready)
                },
                dotColor = when {
                    isReady -> WinLaunchGreen
                    currentVersion != null && !isRefreshing -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.outline
                }
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                VersionIconImage(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = currentVersion != null, onClick = toVersionSettingsScreen),
                    version = currentVersion,
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Minecraft",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(stringResource(R.string.home_edition))
                            if (currentVersion != null && currentVersion.isValid()) {
                                append(" • ")
                                append(currentVersion.getVersionSummary())
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Выбор версии
            var showVersions by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier.guideNode(
                    key = GuideKeys.Main.Step.VersionList,
                    holeShape = GlassPillShape,
                )
            ) {
                PillRow(
                    onClick = {
                        if (versions.isEmpty()) toVersionManageScreen() else showVersions = true
                    },
                    leading = {
                        Icon(
                            modifier = Modifier.size(22.dp),
                            painter = painterResource(R.drawable.ic_box),
                            contentDescription = null,
                        )
                    },
                    text = currentVersion?.getVersionName()
                        ?: stringResource(R.string.versions_manage_install_new),
                )
                DropdownMenu(
                    expanded = showVersions && versions.isNotEmpty(),
                    onDismissRequest = { showVersions = false },
                ) {
                    versions.forEach { item ->
                        DropdownMenuItem(
                            text = {
                                CommonVersionInfoLayout(
                                    version = item,
                                    iconSize = 28.dp,
                                )
                            },
                            onClick = {
                                if (item != currentVersion) VersionsManager.saveVersion(item)
                                showVersions = false
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.home_manage_versions)) },
                        onClick = {
                            showVersions = false
                            toVersionManageScreen()
                        }
                    )
                }
            }

            // Аккаунт
            Box(
                modifier = Modifier.guideNode(
                    key = GuideKeys.Main.Step.Account,
                    holeShape = GlassPillShape,
                )
            ) {
                PillRow(
                    onClick = toAccountManageScreen,
                    leading = {
                        val acc = account
                        if (acc != null) {
                            PlayerFace(
                                account = acc,
                                avatarSize = 24.dp,
                            )
                        } else {
                            Icon(
                                modifier = Modifier.size(22.dp),
                                painter = painterResource(R.drawable.ic_person_outlined),
                                contentDescription = null,
                            )
                        }
                    },
                    text = account?.username ?: stringResource(R.string.account_add_new_account),
                )
            }

            PlayButton(
                enabled = !isRefreshing,
                onClick = {
                    if (currentVersion == null) toVersionManageScreen() else onLaunchGame(null)
                }
            )
        }
    }
}

@Composable
private fun StatusChip(
    text: String,
    dotColor: Color,
) {
    Row(
        modifier = Modifier
            .glass(GlassPillShape)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = dotColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Строка-«таблетка» с иконкой слева и стрелкой справа (выбор версии и аккаунта).
 */
@Composable
private fun PillRow(
    onClick: () -> Unit,
    leading: @Composable () -> Unit,
    text: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(GlassPillShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.55f))
            .glassBorder(GlassPillShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        leading()
        Text(
            modifier = Modifier.weight(1f),
            text = text,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            modifier = Modifier.size(22.dp),
            painter = painterResource(R.drawable.ic_keyboard_arrow_down),
            contentDescription = null,
        )
    }
}

/**
 * Светлая «серебряная» кнопка запуска.
 */
@Composable
private fun PlayButton(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val contentColor = Color(0xFF0B0B0D)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .clip(GlassPillShape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFF4F4F7), Color(0xFFB4B4BC))
                )
            )
            .glassBorder(GlassPillShape)
            .clickable(enabled = enabled, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            modifier = Modifier.size(26.dp),
            painter = painterResource(R.drawable.ic_play_arrow_filled),
            contentDescription = null,
            tint = contentColor,
        )
        Text(
            modifier = Modifier.padding(start = 8.dp),
            text = stringResource(R.string.home_play),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = contentColor,
        )
    }
}

/**
 * Баннер: картинка из макета и подпись внизу.
 */
@Composable
private fun BannerCard(
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.clip(GlassCardShape)
    ) {
        Image(
            modifier = Modifier.fillMaxSize(),
            painter = painterResource(R.drawable.img_home_banner),
            contentDescription = null,
            contentScale = ContentScale.Crop,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))
                )
        )
        Text(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            text = stringResource(R.string.home_banner_tagline),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
        )
        // Рамка поверх картинки
        Box(
            modifier = Modifier
                .fillMaxSize()
                .glassBorder(GlassCardShape)
        )
    }
}

@Composable
private fun CardTitle(
    iconRes: Int,
    title: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            modifier = Modifier.size(20.dp),
            painter = painterResource(iconRes),
            contentDescription = null,
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Быстрый доступ: переходы в каталоги загрузок.
 */
@Composable
private fun QuickAccessCard(
    backStackViewModel: ScreenBackStackViewModel,
    onOpen: (TitledNavKey) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CardTitle(
                iconRes = R.drawable.ic_rocket_launch_filled,
                title = stringResource(R.string.home_quick_access),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickTile(
                    modifier = Modifier.weight(1f),
                    iconRes = R.drawable.ic_star_filled,
                    text = stringResource(R.string.download_category_favorites),
                    onClick = { onOpen(backStackViewModel.downloadFavoritesScreen) },
                )
                QuickTile(
                    modifier = Modifier.weight(1f),
                    iconRes = R.drawable.ic_extension_outlined,
                    text = stringResource(R.string.home_quick_modpacks),
                    onClick = { onOpen(backStackViewModel.downloadModPackScreen) },
                )
                QuickTile(
                    modifier = Modifier.weight(1f),
                    iconRes = R.drawable.ic_format_paint_outlined,
                    text = stringResource(R.string.home_quick_resource_packs),
                    onClick = { onOpen(backStackViewModel.downloadResourcePackScreen) },
                )
                QuickTile(
                    modifier = Modifier.weight(1f),
                    iconRes = R.drawable.ic_blur_circular_outlined,
                    text = stringResource(R.string.home_quick_shaders),
                    onClick = { onOpen(backStackViewModel.downloadShadersScreen) },
                )
            }
        }
    }
}

@Composable
private fun QuickTile(
    iconRes: Int,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.55f))
            .glassBorder(shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            modifier = Modifier.size(22.dp),
            painter = painterResource(iconRes),
            contentDescription = null,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Новости. Пока без сетевого источника: показывается приветствие версии.
 */
@Composable
private fun NewsCard(
    modifier: Modifier = Modifier,
) {
    GlassCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CardTitle(
                iconRes = R.drawable.ic_info_outlined,
                title = stringResource(R.string.home_news),
            )
            Text(
                text = stringResource(R.string.home_news_title),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.home_news_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Информация о лаунчере: выделенная под игру память, версия Android и версия WinLaunch.
 */
@Composable
private fun InfoCard(
    modifier: Modifier = Modifier,
) {
    val ramMb = GameSettings.ramAllocation.state
    val ramText = when {
        ramMb == null -> "—"
        ramMb % 1024 == 0 -> "${ramMb / 1024} GB"
        else -> "$ramMb MB"
    }

    GlassCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CardTitle(
                iconRes = R.drawable.ic_dashboard_outlined,
                title = stringResource(R.string.home_info),
            )
            InfoLine(
                iconRes = R.drawable.ic_dns_outlined,
                text = stringResource(R.string.home_info_ram, ramText),
            )
            InfoLine(
                iconRes = R.drawable.ic_android_filled,
                text = stringResource(R.string.home_info_android, Build.VERSION.RELEASE),
            )
            InfoLine(
                iconRes = R.drawable.ic_box,
                text = stringResource(R.string.home_info_version, BuildConfig.VERSION_NAME),
            )
        }
    }
}

@Composable
private fun InfoLine(
    iconRes: Int,
    text: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            modifier = Modifier.size(16.dp),
            painter = painterResource(iconRes),
            contentDescription = null,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
