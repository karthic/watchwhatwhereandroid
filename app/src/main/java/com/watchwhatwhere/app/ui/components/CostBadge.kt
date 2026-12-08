package com.watchwhatwhere.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.watchwhatwhere.app.data.model.ViewCosts
import com.watchwhatwhere.app.ui.theme.CostBadgeColors

/**
 * A watch link's cost as the website's badge: “FREE”, “SUB”, “PLUS”, “RENT”, “BUY” or “WATCH”
 * in the cost's colours ([ViewCosts.badgeText], [CostBadgeColors.forCost]). Silent for TalkBack:
 * the item it is on says the cost in words.
 */
@Composable
fun CostBadge(viewcost: String?, modifier: Modifier = Modifier) {
    val colors = CostBadgeColors.forCost(viewcost)
    Box(
        modifier = modifier
            .background(colors.container, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = ViewCosts.badgeText(viewcost),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = colors.content,
            maxLines = 1,
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}
