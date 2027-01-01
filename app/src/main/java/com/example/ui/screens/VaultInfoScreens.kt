package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.VaultWarning

enum class VaultInfoPage(@StringRes val topBarTitleRes: Int) {
    HOW_TO_USE(R.string.info_how_to_use),
    PRIVACY_POLICY(R.string.info_privacy_policy),
    TERMS_AND_CONDITIONS(R.string.info_terms)
}

private data class InfoGuideCardData(
    @StringRes val titleRes: Int,
    @StringRes val bodyRes: Int,
    val icon: ImageVector? = null,
    val isWarning: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultInfoScreen(
    page: VaultInfoPage,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val spec = when (page) {
        VaultInfoPage.HOW_TO_USE -> InfoPageSpec(
            headerTitleRes = R.string.guide_header_title,
            headerSubtitleRes = R.string.guide_header_subtitle,
            headerIcon = Icons.AutoMirrored.Outlined.HelpOutline,
            cards = listOf(
                InfoGuideCardData(
                    titleRes = R.string.guide_step1_title,
                    bodyRes = R.string.guide_step1_body,
                    icon = Icons.Outlined.AddCircleOutline
                ),
                InfoGuideCardData(
                    titleRes = R.string.guide_step2_title,
                    bodyRes = R.string.guide_step2_body,
                    icon = Icons.Outlined.Visibility
                ),
                InfoGuideCardData(
                    titleRes = R.string.guide_step3_title,
                    bodyRes = R.string.guide_step3_body,
                    icon = Icons.Outlined.Lock
                ),
                InfoGuideCardData(
                    titleRes = R.string.guide_step4_title,
                    bodyRes = R.string.guide_step4_body,
                    icon = Icons.Outlined.EditNote
                ),
                InfoGuideCardData(
                    titleRes = R.string.guide_step5_title,
                    bodyRes = R.string.guide_step5_body,
                    icon = Icons.Outlined.WarningAmber,
                    isWarning = true
                )
            )
        )

        VaultInfoPage.PRIVACY_POLICY -> InfoPageSpec(
            headerTitleRes = R.string.privacy_header_title,
            headerSubtitleRes = R.string.last_updated_jan_2027,
            headerIcon = Icons.Outlined.PrivacyTip,
            cards = listOf(
                InfoGuideCardData(R.string.privacy_s1_title, R.string.privacy_s1_body),
                InfoGuideCardData(R.string.privacy_s2_title, R.string.privacy_s2_body),
                InfoGuideCardData(R.string.privacy_s3_title, R.string.privacy_s3_body),
                InfoGuideCardData(R.string.privacy_s4_title, R.string.privacy_s4_body),
                InfoGuideCardData(R.string.privacy_s5_title, R.string.privacy_s5_body),
                InfoGuideCardData(R.string.privacy_s6_title, R.string.privacy_s6_body)
            )
        )

        VaultInfoPage.TERMS_AND_CONDITIONS -> InfoPageSpec(
            headerTitleRes = R.string.terms_header_title,
            headerSubtitleRes = R.string.last_updated_jan_2027,
            headerIcon = Icons.Outlined.Gavel,
            cards = listOf(
                InfoGuideCardData(R.string.terms_s1_title, R.string.terms_s1_body),
                InfoGuideCardData(R.string.terms_s2_title, R.string.terms_s2_body),
                InfoGuideCardData(R.string.terms_s3_title, R.string.terms_s3_body),
                InfoGuideCardData(R.string.terms_s4_title, R.string.terms_s4_body)
            )
        )
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("info_screen_${page.name.lowercase()}"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("info_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = stringResource(R.string.back_cd),
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        },
                        title = {
                            Text(
                                text = stringResource(page.topBarTitleRes),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 28.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "info_header") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = spec.headerIcon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(spec.headerTitleRes),
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(spec.headerSubtitleRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                itemsIndexed(
                    items = spec.cards,
                    key = { index, _ -> "${page.name}_card_$index" }
                ) { index, card ->
                    InfoSectionCard(
                        index = index + 1,
                        card = card
                    )
                }

                item(key = "info_offline_footer") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.info_offline_footer),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoSectionCard(
    index: Int,
    card: InfoGuideCardData
) {
    val containerColor = if (card.isWarning) {
        VaultWarning.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (card.isWarning) {
        VaultWarning.copy(alpha = 0.4f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val accentColor = if (card.isWarning) {
        VaultWarning
    } else {
        MaterialTheme.colorScheme.primary
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (card.isWarning) 0.dp else 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (card.icon != null) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = card.icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = index.toString(),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(card.titleRes),
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(card.bodyRes),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        lineHeight = 21.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private data class InfoPageSpec(
    @StringRes val headerTitleRes: Int,
    @StringRes val headerSubtitleRes: Int,
    val headerIcon: ImageVector,
    val cards: List<InfoGuideCardData>
)
