package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMeteoColors
import com.example.ui.theme.MeteoMonoSmall

/**
 * Compact horizontal selector chip with tight visual footprint (uniform 5.dp gap between neighbors)
 * while maintaining a full 48.dp accessible touch target via [minimumInteractiveComponentSize].
 */
@Composable
fun CompactSelectChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null,
    selectedContainerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedBorderColor: Color = selectedContentColor.copy(alpha = 0.55f),
    useMonoFont: Boolean = true
) {
    val colorScheme = MaterialTheme.colorScheme
    val meteoColors = LocalMeteoColors.current
    val bgColor = if (selected) selectedContainerColor else colorScheme.surface
    val textColor = if (selected) selectedContentColor else colorScheme.onSurface
    val borderColor = if (selected) selectedBorderColor else meteoColors.cardBorder

    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 2.5.dp)
                .defaultMinSize(minWidth = 43.dp),
            shape = RoundedCornerShape(10.dp),
            color = bgColor,
            border = BorderStroke(if (selected) 1.2.dp else 1.dp, borderColor)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
            ) {
                if (leadingDotColor != null) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(leadingDotColor)
                    )
                }
                Text(
                    text = label,
                    style = if (useMonoFont) MeteoMonoSmall else MaterialTheme.typography.labelMedium,
                    color = textColor,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
