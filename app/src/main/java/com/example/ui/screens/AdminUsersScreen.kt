package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.JoinRequest
import com.example.data.OperatorProfile
import com.example.data.Warehouse
import com.example.data.WarehouseMember
import com.example.ui.components.LiveSyncPill
import com.example.ui.components.MonoBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalBulkSemanticColors

@Composable
fun AdminUsersScreen(
    warehouse: Warehouse,
    activeOperatorLabel: String,
    members: List<WarehouseMember>,
    pendingRequests: List<JoinRequest>,
    operators: List<OperatorProfile>,
    onCopyCodeToast: (String) -> Unit,
    onOpenWarehouseSwitcher: () -> Unit,
    onApproveJoinRequest: (JoinRequest, Boolean) -> Unit,
    onRejectJoinRequest: (JoinRequest) -> Unit,
    onToggleMemberRole: (WarehouseMember) -> Unit,
    onRemoveMember: (WarehouseMember) -> Unit,
    onAddOperator: (fullName: String, code: String, onClear: () -> Unit) -> Unit,
    onSelectOperatorTag: (String) -> Unit,
    onDeleteOperator: (OperatorProfile) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val semanticColors = LocalBulkSemanticColors.current

    var newOpName by remember { mutableStateOf("") }
    var newOpCode by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Live Sync Share Code Card
        item(key = "live_sync_share_card") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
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
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = warehouse.name,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Share this code so other devices sync live",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        LiveSyncPill()
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "WAREHOUSE JOIN CODE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = warehouse.joinCode,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(warehouse.joinCode))
                                        onCopyCodeToast("Join code ${warehouse.joinCode} copied")
                                    },
                                    modifier = Modifier.testTag("copy_join_code_button")
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy Join Code")
                                }
                                OutlinedButton(
                                    onClick = onOpenWarehouseSwitcher,
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Switch", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Pending Team Join Requests
        if (pendingRequests.isNotEmpty()) {
            item(key = "pending_join_requests_card") {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.2.dp, semanticColors.amber.copy(alpha = 0.6f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Pending Live Sync Requests (${pendingRequests.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = semanticColors.amber
                        )
                        pendingRequests.forEachIndexed { idx, req ->
                            if (idx > 0) HorizontalDivider(color = semanticColors.cardBorder)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = req.displayName,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { onApproveJoinRequest(req, false) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = semanticColors.emerald,
                                            contentColor = Color.White
                                        ),
                                        modifier = Modifier.height(42.dp)
                                    ) {
                                        Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Approve User", style = MaterialTheme.typography.labelMedium)
                                    }
                                    OutlinedButton(
                                        onClick = { onApproveJoinRequest(req, true) },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(42.dp)
                                    ) {
                                        Text("As Admin", style = MaterialTheme.typography.labelMedium)
                                    }
                                    IconButton(onClick = { onRejectJoinRequest(req) }) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Reject request",
                                            tint = semanticColors.rose
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Connected Google Team Members
        item(key = "connected_team_card") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, semanticColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Connected Team Members (${members.size})",
                        style = MaterialTheme.typography.titleMedium
                    )
                    members.forEachIndexed { idx, member ->
                        if (idx > 0) HorizontalDivider(color = semanticColors.cardBorder)
                        val isOwner = member.memberUid == warehouse.ownerId
                        val isAdmin = member.role == "ADMIN"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(text = member.displayName, style = MaterialTheme.typography.titleSmall)
                                    MonoBadge(
                                        text = if (isOwner) "OWNER" else member.role,
                                        containerColor = if (isAdmin) semanticColors.amberContainer else MaterialTheme.colorScheme.primaryContainer,
                                        contentColor = if (isAdmin) semanticColors.onAmberContainer else MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            if (!isOwner) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { onToggleMemberRole(member) }) {
                                        Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (isAdmin) "Demote" else "Admin",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                    IconButton(onClick = { onRemoveMember(member) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove ${member.displayName}",
                                            tint = semanticColors.rose
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Create Operator Shift Profile (mirrors HTML Users creation without plaintext passwords)
        item(key = "create_operator_card") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, semanticColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Create Operator Profile", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Tag stock movements with an Operator ID on shared warehouse devices.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = newOpName,
                            onValueChange = { newOpName = it },
                            label = { Text("Full Name") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("new_operator_name_input")
                        )
                        OutlinedTextField(
                            value = newOpCode,
                            onValueChange = { newOpCode = it.uppercase() },
                            label = { Text("User / Op ID") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("new_operator_code_input")
                        )
                    }

                    Button(
                        onClick = {
                            onAddOperator(newOpName, newOpCode) {
                                newOpName = ""
                                newOpCode = ""
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("add_operator_button")
                    ) {
                        Text("Add Operator", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        // 5. Operator Profiles List
        item(key = "operators_list_card") {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, semanticColors.cardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Operators (${operators.size})", style = MaterialTheme.typography.titleMedium)
                        MonoBadge(
                            text = "Active: $activeOperatorLabel",
                            containerColor = semanticColors.emeraldContainer,
                            contentColor = semanticColors.onEmeraldContainer
                        )
                    }

                    if (operators.isEmpty()) {
                        Text(
                            text = "No operator profiles created yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        operators.forEachIndexed { idx, op ->
                            if (idx > 0) HorizontalDivider(color = semanticColors.cardBorder)
                            val isSelected = activeOperatorLabel.equals(op.operatorCode, ignoreCase = true)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Badge,
                                        contentDescription = null,
                                        tint = if (isSelected) semanticColors.emerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Column {
                                        Text(text = op.fullName, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "ID: ${op.operatorCode}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = { onSelectOperatorTag(op.operatorCode) }) {
                                        Text(
                                            text = if (isSelected) "Active" else "Use ID",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) semanticColors.emerald else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { onDeleteOperator(op) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove ${op.operatorCode}",
                                            tint = semanticColors.rose
                                        )
                                    }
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
