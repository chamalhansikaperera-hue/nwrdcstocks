package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Outbox
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.LiveStockItem
import com.example.ui.components.MonoBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalBulkSemanticColors

private data class OutboundProductGroup(
    val partNumber: String,
    val description: String,
    val totalQty: Long,
    val fefoBatches: List<LiveStockItem>,
)

@Composable
fun UserOutboundScreen(
    liveStock: List<LiveStockItem>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onConfirmOutbound: (stockItem: LiveStockItem, outQtyText: String) -> Unit,
) {
    val semanticColors = LocalBulkSemanticColors.current

    var expandedPart by remember { mutableStateOf<String?>(null) }
    var pickedStockId by remember { mutableStateOf<String?>(null) }

    val groupedProducts = remember(liveStock, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val map = linkedMapOf<String, MutableList<LiveStockItem>>()
        liveStock.filter { it.quantity > 0L }.forEach { item ->
            map.getOrPut(item.partNumber) { mutableListOf() }.add(item)
        }
        map.entries.map { (partNo, items) ->
            val sorted = items.sortedWith(compareBy<LiveStockItem> { it.expireDate }.thenBy { it.location })
            OutboundProductGroup(
                partNumber = partNo,
                description = sorted.first().description,
                totalQty = sorted.sumOf { it.quantity },
                fefoBatches = sorted
            )
        }.filter { group ->
            q.isEmpty() ||
                group.description.lowercase().contains(q) ||
                group.partNumber.lowercase().contains(q)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "outbound_header_card") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, semanticColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Outbound", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "(FEFO)",
                            style = MaterialTheme.typography.labelLarge,
                            color = semanticColors.amber
                        )
                    }

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search Description or Part No...") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("outbound_search_input")
                    )
                }
            }
        }

        if (groupedProducts.isEmpty()) {
            item(key = "outbound_empty") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, semanticColors.cardBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Outbox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = "No stock items available for outbound",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(groupedProducts, key = { it.partNumber }) { group ->
                val isExpanded = expandedPart == group.partNumber

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        width = if (isExpanded) 1.5.dp else 1.dp,
                        color = if (isExpanded) semanticColors.rose else semanticColors.cardBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isExpanded) {
                                        expandedPart = null
                                        pickedStockId = null
                                    } else {
                                        expandedPart = group.partNumber
                                        pickedStockId = group.fefoBatches.firstOrNull()?.id
                                    }
                                }
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    MonoBadge(
                                        text = group.partNumber,
                                        containerColor = semanticColors.roseContainer,
                                        contentColor = semanticColors.onRoseContainer
                                    )
                                    Text(
                                        text = "${group.fefoBatches.size} batch${if (group.fefoBatches.size > 1) "es" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = group.description,
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = group.totalQty.toString(),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                )
                                Icon(
                                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        AnimatedVisibility(visible = isExpanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                HorizontalDivider(color = semanticColors.cardBorder)
                                group.fefoBatches.forEachIndexed { idx, batch ->
                                    val isPicked = pickedStockId == batch.id
                                    val isFirstFefo = idx == 0
                                    OutboundBatchCard(
                                        batch = batch,
                                        isFirstFefo = isFirstFefo,
                                        isPicked = isPicked,
                                        onTogglePick = {
                                            pickedStockId = if (isPicked) null else batch.id
                                        },
                                        onConfirmOutbound = onConfirmOutbound
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun OutboundBatchCard(
    batch: LiveStockItem,
    isFirstFefo: Boolean,
    isPicked: Boolean,
    onTogglePick: () -> Unit,
    onConfirmOutbound: (LiveStockItem, String) -> Unit
) {
    val semanticColors = LocalBulkSemanticColors.current
    var outQtyText by remember(batch.id, batch.quantity) { mutableStateOf("") }

    val borderColor = when {
        isPicked -> semanticColors.rose
        isFirstFefo -> semanticColors.amber
        else -> semanticColors.cardBorder
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(if (isPicked || isFirstFefo) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onTogglePick)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MonoBadge(
                            text = batch.location,
                            containerColor = MaterialTheme.colorScheme.onSurface,
                            contentColor = MaterialTheme.colorScheme.surface
                        )
                        MonoBadge(
                            text = batch.wdr,
                            containerColor = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            borderColor = semanticColors.cardBorder
                        )
                        if (isFirstFefo) {
                            MonoBadge(
                                text = "FEFO #1",
                                containerColor = semanticColors.amberContainer,
                                contentColor = semanticColors.onAmberContainer
                            )
                        }
                    }
                    Text(
                        text = "Expire: ${batch.expireDate}",
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = batch.quantity.toString(),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = semanticColors.emerald
                )
            }

            AnimatedVisibility(visible = isPicked) {
                Column {
                    HorizontalDivider(color = semanticColors.cardBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = outQtyText,
                            onValueChange = { input -> outQtyText = input.filter { it.isDigit() } },
                            placeholder = { Text("Out Qty (Max ${batch.quantity})") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("outbound_qty_input")
                        )
                        Button(
                            onClick = { onConfirmOutbound(batch, outQtyText) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = semanticColors.rose,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(52.dp)
                                .testTag("confirm_outbound_button")
                        ) {
                            Text("Confirm Out", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
}
