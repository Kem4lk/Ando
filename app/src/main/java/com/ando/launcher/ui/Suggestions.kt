package com.ando.launcher.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ando.launcher.model.Suggestion
import com.ando.launcher.ui.theme.AndoTextPrimary
import com.ando.launcher.ui.theme.AndoTextSecondary
import com.ando.launcher.ui.theme.AndoTextTertiary

/** Home with no cards: two or three things to do next, one card, a row each. */
@Composable
fun SuggestionsCard(items: List<Suggestion>) {
    FeedCard(padding = 8.dp) {
        Text(
            "Önerilen",
            style = MaterialTheme.typography.labelLarge,
            color = AndoTextSecondary,
            modifier = Modifier.padding(start = 10.dp, top = 6.dp, bottom = 2.dp),
        )
        items.forEach { s ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = s.onClick)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
            ) {
                if (s.round && s.icon != null) {
                    Image(s.icon, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(38.dp).clip(CircleShape))
                } else {
                    AppGlyph(s.appName, s.icon, s.iconRes, s.accent, 38.dp)
                }
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(
                        s.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = AndoTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        s.detail,
                        style = MaterialTheme.typography.labelMedium,
                        color = AndoTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = AndoTextTertiary, modifier = Modifier.size(22.dp))
            }
        }
    }
}
