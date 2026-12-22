package com.kanime.app.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Devices
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kanime.app.R
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.KAnimeTheme
import com.kanime.app.ui.theme.KanimeSpacing
import com.kanime.app.ui.theme.LocalClassicTheme
import com.kanime.app.ui.theme.LocalLiquidGlass

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val classic = LocalClassicTheme.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = KanimeSpacing.lg, vertical = KanimeSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = if (classic) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmallEmphasized,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        )

        if (onActionClick != null) {
            val padding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
            val target = Modifier.heightIn(min = KanimeSpacing.minTouchTarget)
            val content: @Composable RowScope.() -> Unit = {
                Text(
                    text = actionLabel ?: stringResource(R.string.action_see_all),
                    style = if (classic) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelMediumEmphasized
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = if (classic) IconTint.GREEN.color else LocalContentColor.current,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (LocalLiquidGlass.current) {
                KanimeCard(
                    modifier = target,
                    shape = CircleShape,
                    onClick = onActionClick
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        content = content
                    )
                }
            } else if (classic) {
                KanimeTextButton(onActionClick, target, contentPadding = padding, content = content)
            } else {
                KanimeTonalButton(onActionClick, target, contentPadding = padding, content = content)
            }
        }
    }
}

@Preview(name = "SectionHeader Light", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_NO, device = Devices.PHONE)
@Preview(name = "SectionHeader Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, device = Devices.PHONE)
@Composable
private fun SectionHeaderPreview() {
    KAnimeTheme(animateTransition = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            SectionHeader(title = "Trending", onActionClick = {})
        }
    }
}
