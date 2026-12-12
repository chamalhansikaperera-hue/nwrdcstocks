package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoveToInbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.ArrivalBatch
import com.example.data.LocationMaster
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.LocationAutocompleteField
import com.example.ui.components.MonoBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalBulkSemanticColors

private data class InboundProductGroup(
    val partNumber: String,
    val description: String,
    val totalQty: Long,
    val batches: List<ArrivalBatch>,
)

@Composable
fun UserInboundScreen(
    arrivals: List<ArrivalBatch>,
    locations: List<LocationMaster>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onConfirmInbound: (
        arrival: ArrivalBatch,
        editedWdr: String,
        editedExpire: String,
        qtyText: String,
        toLocation: String
    ) -> Unit,
) {
    val semanticColors = LocalBulkSemanticColors.current
    val totalPendingUnits = remember(arrivals) { arrivals.sumOf { it.quantity } }

    var expandedPart by remember { mutableStateOf<String?>(null) }
    var selectedBatchId by remember { mutableStateOf<String?>(null) }

    val groupedProducts = remember(arrivals, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val map = linkedMapOf<String, MutableList<ArrivalBatch>>()
        arrivals.forEach { batch ->
            map.getOrPut(batch.partNumber) { mutableListOf() }.add(batch)
        }
        map.entries.map { (partNo, batches) ->
            InboundProductGroup(
                partNumber = partNo,
                description = batches.first().description,
                totalQty = batches.sumOf { it.quantity },
                batches = batches.sortedBy { it.expireDate }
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
        item(key = "inbound_header_card") {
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
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Inbound", style = MaterialTheme.typography.titleMedium)
                        MonoBadge(
                            text = "$totalPendingUnits Pending",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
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
                            .testTag("inbound_search_input")
                    )
                }
            }
        }

        if (groupedProducts.isEmpty()) {
            item(key = "inbound_empty") {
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
                            imageVector = Icons.Rounded.MoveToInbox,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(40.dp)
                        )
                        Text(
                            text = if (arrivals.isEmpty()) "No pending arrival items" else "No matching arrival items",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(groupedProducts, key = { it.partNumber }) { group ->
                val isExpanded = expandedPart == group.partNumber
                val activeBatch = if (isExpanded) {
                    group.batches.firstOrNull { it.id == selectedBatchId } ?: group.batches.first()
                } else null

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(
                        width = if (isExpanded) 1.5.dp else 1.dp,
                        color = if (isExpanded) MaterialTheme.colorScheme.primary else semanticColors.cardBorder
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
                                        selectedBatchId = null
                                    } else {
                                        expandedPart = group.partNumber
                                        selectedBatchId = group.batches.firstOrNull()?.id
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
                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "${group.batches.size} batch${if (group.batches.size > 1) "es" else ""}",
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
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = if (isExpanded) "Collapse" else "Expand",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        AnimatedVisibility(visible = isExpanded && activeBatch != null) {
                            if (activeBatch != null) {
                                InboundBatchPutawayPanel(
                                    batches = group.batches,
                                    activeBatch = activeBatch,
                                    locations = locations,
                                    onSelectBatch = { selectedBatchId = it.id },
                                    onConfirmInbound = onConfirmInbound
                                )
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
private fun InboundBatchPutawayPanel(
    batches: List<ArrivalBatch>,
    activeBatch: ArrivalBatch,
    locations: List<LocationMaster>,
    onSelectBatch: (ArrivalBatch) -> Unit,
    onConfirmInbound: (ArrivalBatch, String, String, String, String) -> Unit
) {
    val semanticColors = LocalBulkSemanticColors.current
    var editWdr by remember(activeBatch.id) { mutableStateOf(activeBatch.wdr) }
    var editExpire by remember(activeBatch.id) { mutableStateOf(activeBatch.expireDate) }
    var qtyText by remember(activeBatch.id, activeBatch.quantity) { mutableStateOf(activeBatch.quantity.toString()) }
    var toLocation by remember(activeBatch.id) { mutableStateOf("") }

    LaunchedEffect(activeBatch.id, activeBatch.quantity) {
        editWdr = activeBatch.wdr
        editExpire = activeBatch.expireDate
        qtyText = activeBatch.quantity.toString()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HorizontalDivider(color = semanticColors.cardBorder)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            batches.forEach { batch ->
                val selected = batch.id == activeBatch.id
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (selected) MaterialTheme.colorScheme.primary else semanticColors.cardBorder
                    ),
                    modifier = Modifier.clickable { onSelectBatch(batch) }
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = batch.wdr,
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${batch.expireDate} • Qty: ${batch.quantity}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) Color.White.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            border = BorderStroke(1.dp, semanticColors.cardBorder)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editWdr,
                        onValueChange = { editWdr = it.uppercase() },
                        label = { Text("WDR") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { input -> qtyText = input.filter { it.isDigit() } },
                        label = { Text("Qty (Max ${activeBatch.quantity})") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                IsoDatePickerField(
                    label = "Expire Date",
                    value = editExpire,
                    onValueChange = { editExpire = it },
                    modifier = Modifier.fillMaxWidth(),
                    testTagPrefix = "inbound_expire"
                )

                LocationAutocompleteField(
                    label = "Target Location",
                    value = toLocation,
                    onValueChange = { toLocation = it },
                    locations = locations,
                    placeholder = "Select or type Location...",
                    testTagPrefix = "inbound_location"
                )

                Button(
                    onClick = {
                        onConfirmInbound(activeBatch, editWdr, editExpire, qtyText, toLocation)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = semanticColors.emerald,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("confirm_inbound_button")
                ) {
                    Text("Confirm Inbound", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
