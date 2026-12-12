package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Warehouse
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.signOutFromGoogle
import com.example.data.AdminTab
import com.example.data.BulkHandlingRepository
import com.example.data.UiState
import com.example.data.UserTab
import com.example.data.WorkspaceRoleMode
import com.example.ui.components.BulkConfirmDialog
import com.example.ui.components.EditReportDialog
import com.example.ui.components.LiveSyncPill
import com.example.ui.components.MonoBadge
import com.example.ui.components.StockEntryDialog
import com.example.ui.components.WarehouseSwitcherDialog
import com.example.ui.screens.AdminLiveStockScreen
import com.example.ui.screens.AdminReportsScreen
import com.example.ui.screens.AdminUploadsScreen
import com.example.ui.screens.AdminUsersScreen
import com.example.ui.screens.UserInboundScreen
import com.example.ui.screens.UserOutboundScreen
import com.example.ui.screens.UserStockScreen
import com.example.ui.theme.LocalBulkSemanticColors
import com.example.viewmodel.BulkDashboardData
import com.example.viewmodel.BulkHandlingViewModel
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun MainShellScreen(
    currentUserId: String,
    currentUserName: String,
    currentUserEmail: String?,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: BulkHandlingViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                BulkHandlingViewModel(
                    repository = BulkHandlingRepository(db),
                    currentUserId = currentUserId,
                    currentUserName = currentUserName,
                    currentUserEmail = currentUserEmail
                )
            }
        }
    )

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val roleMode by viewModel.roleMode.collectAsStateWithLifecycle()
    val activeUserTab by viewModel.activeUserTab.collectAsStateWithLifecycle()
    val activeAdminTab by viewModel.activeAdminTab.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val confirmDialog by viewModel.confirmDialog.collectAsStateWithLifecycle()
    val stockEntryDialog by viewModel.stockEntryDialog.collectAsStateWithLifecycle()
    val editReportTarget by viewModel.editReportTarget.collectAsStateWithLifecycle()
    val showWarehouseDialog by viewModel.showWarehouseDialog.collectAsStateWithLifecycle()

    val selectedStockLocation by viewModel.selectedStockLocation.collectAsStateWithLifecycle()
    val stockSearchQuery by viewModel.stockSearchQuery.collectAsStateWithLifecycle()
    val inboundSearchQuery by viewModel.inboundSearchQuery.collectAsStateWithLifecycle()
    val outboundSearchQuery by viewModel.outboundSearchQuery.collectAsStateWithLifecycle()
    val reportFilter by viewModel.reportFilter.collectAsStateWithLifecycle()
    val reportSearchQuery by viewModel.reportSearchQuery.collectAsStateWithLifecycle()
    val adminStockSearchQuery by viewModel.adminStockSearchQuery.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val semanticColors = LocalBulkSemanticColors.current

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { (msg, _) ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = msg,
                duration = SnackbarDuration.Short
            )
        }
    }

    // Handle back press on secondary tabs to return to primary tab cleanly
    val isSecondaryTab = (roleMode == WorkspaceRoleMode.USER && activeUserTab != UserTab.STOCK) ||
        (roleMode == WorkspaceRoleMode.ADMIN && activeAdminTab != AdminTab.UPLOADS)
    BackHandler(enabled = isSecondaryTab) {
        if (roleMode == WorkspaceRoleMode.USER) {
            viewModel.selectUserTab(UserTab.STOCK)
        } else {
            viewModel.selectAdminTab(AdminTab.UPLOADS)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.onSurface,
                    contentColor = MaterialTheme.colorScheme.surface
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (val state = dashboardState) {
                UiState.Loading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Connecting live warehouse sync...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is UiState.Error -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                            .widthIn(max = 380.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = semanticColors.rose,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = "Sync Error",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { viewModel.bootstrap() }) {
                                Text("Retry")
                            }
                            Button(
                                onClick = {
                                    signOutFromGoogle(credentialManager, scope)
                                }
                            ) {
                                Text("Sign Out")
                            }
                        }
                    }
                }

                is UiState.Success -> {
                    val data = state.data
                    val effectiveRoleMode = if (data.isWarehouseAdmin) roleMode else WorkspaceRoleMode.USER

                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val isExpanded = maxWidth >= 840.dp

                        Column(modifier = Modifier.fillMaxSize()) {
                            TopShellHeader(
                                data = data,
                                roleMode = effectiveRoleMode,
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = onToggleTheme,
                                onToggleRoleMode = {
                                    val next = if (effectiveRoleMode == WorkspaceRoleMode.ADMIN) {
                                        WorkspaceRoleMode.USER
                                    } else {
                                        WorkspaceRoleMode.ADMIN
                                    }
                                    viewModel.setRoleMode(next)
                                },
                                onOpenWarehouseSwitcher = { viewModel.setShowWarehouseDialog(true) },
                                onResetData = { viewModel.promptResetOperationalData() },
                                onSignOut = { signOutFromGoogle(credentialManager, scope) }
                            )

                            if (isBusy) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }

                            if (!isExpanded) {
                                IconGridMenuBar(
                                    roleMode = effectiveRoleMode,
                                    activeUserTab = activeUserTab,
                                    activeAdminTab = activeAdminTab,
                                    inboundPendingCount = data.arrivals.size,
                                    pendingJoinCount = data.pendingJoinRequests.size,
                                    onSelectUserTab = viewModel::selectUserTab,
                                    onSelectAdminTab = viewModel::selectAdminTab
                                )
                            }

                            Row(modifier = Modifier.weight(1f)) {
                                if (isExpanded) {
                                    AdaptiveSideRail(
                                        roleMode = effectiveRoleMode,
                                        activeUserTab = activeUserTab,
                                        activeAdminTab = activeAdminTab,
                                        inboundPendingCount = data.arrivals.size,
                                        pendingJoinCount = data.pendingJoinRequests.size,
                                        onSelectUserTab = viewModel::selectUserTab,
                                        onSelectAdminTab = viewModel::selectAdminTab
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .navigationBarsPadding(),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .widthIn(max = 880.dp)
                                    ) {
                                        if (effectiveRoleMode == WorkspaceRoleMode.USER) {
                                            when (activeUserTab) {
                                                UserTab.STOCK -> UserStockScreen(
                                                    locations = data.locations,
                                                    liveStock = data.liveStock,
                                                    selectedLocation = selectedStockLocation,
                                                    searchQuery = stockSearchQuery,
                                                    onSelectedLocationChange = viewModel::setSelectedStockLocation,
                                                    onSearchQueryChange = viewModel::setStockSearchQuery,
                                                    onAddNewProduct = viewModel::openAddStockDialog
                                                )

                                                UserTab.INBOUND -> UserInboundScreen(
                                                    arrivals = data.arrivals,
                                                    locations = data.locations,
                                                    searchQuery = inboundSearchQuery,
                                                    onSearchQueryChange = viewModel::setInboundSearchQuery,
                                                    onConfirmInbound = viewModel::promptInboundPutaway
                                                )

                                                UserTab.OUTBOUND -> UserOutboundScreen(
                                                    liveStock = data.liveStock,
                                                    searchQuery = outboundSearchQuery,
                                                    onSearchQueryChange = viewModel::setOutboundSearchQuery,
                                                    onConfirmOutbound = viewModel::promptOutboundDispatch
                                                )
                                            }
                                        } else {
                                            when (activeAdminTab) {
                                                AdminTab.UPLOADS -> AdminUploadsScreen(
                                                    locations = data.locations,
                                                    pendingArrivalLines = data.arrivals.size,
                                                    onImportLocationsCsv = viewModel::promptImportLocationsCsv,
                                                    onImportArrivalsCsv = viewModel::promptImportArrivalsCsv,
                                                    onClearArrivals = viewModel::promptClearArrivals,
                                                    onDeleteLocation = viewModel::promptDeleteLocation
                                                )

                                                AdminTab.REPORTS -> AdminReportsScreen(
                                                    transactions = data.transactions,
                                                    filter = reportFilter,
                                                    searchQuery = reportSearchQuery,
                                                    onFilterChange = viewModel::setReportFilter,
                                                    onSearchQueryChange = viewModel::setReportSearchQuery,
                                                    onEditTransaction = viewModel::openEditReportDialog,
                                                    onRemoveTransaction = viewModel::promptRemoveTransaction
                                                )

                                                AdminTab.LIVE_STOCK -> AdminLiveStockScreen(
                                                    liveStock = data.liveStock,
                                                    searchQuery = adminStockSearchQuery,
                                                    onSearchQueryChange = viewModel::setAdminStockSearchQuery,
                                                    onImportLiveStockCsv = viewModel::promptImportLiveStockCsv,
                                                    onAddStock = { viewModel.openAddStockDialog("") },
                                                    onEditStock = viewModel::openEditStockDialog,
                                                    onDeleteStock = viewModel::promptDeleteLiveStock
                                                )

                                                AdminTab.USERS -> AdminUsersScreen(
                                                    warehouse = data.activeWarehouse,
                                                    activeOperatorLabel = data.activeOperatorLabel,
                                                    members = data.members,
                                                    pendingRequests = data.pendingJoinRequests,
                                                    operators = data.operators,
                                                    onCopyCodeToast = { msg -> viewModel.emitToast(msg) },
                                                    onOpenWarehouseSwitcher = { viewModel.setShowWarehouseDialog(true) },
                                                    onApproveJoinRequest = viewModel::approveJoinRequest,
                                                    onRejectJoinRequest = viewModel::rejectJoinRequest,
                                                    onToggleMemberRole = viewModel::toggleMemberAdminRole,
                                                    onRemoveMember = viewModel::promptRemoveMember,
                                                    onAddOperator = viewModel::promptAddOperator,
                                                    onSelectOperatorTag = viewModel::setActiveOperatorLabel,
                                                    onDeleteOperator = viewModel::promptDeleteOperator
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active Modals
                    stockEntryDialog?.let { entryState ->
                        StockEntryDialog(
                            initialState = entryState,
                            locations = data.locations,
                            quickPickCatalog = data.quickPickCatalog,
                            onDismiss = viewModel::dismissStockEntryDialog,
                            onSubmit = viewModel::promptSaveStockEntry
                        )
                    }

                    editReportTarget?.let { tx ->
                        EditReportDialog(
                            transaction = tx,
                            locations = data.locations,
                            onDismiss = viewModel::dismissEditReportDialog,
                            onSubmit = viewModel::promptSaveEditedTransaction
                        )
                    }

                    if (showWarehouseDialog) {
                        WarehouseSwitcherDialog(
                            warehouses = data.warehouses,
                            activeWarehouseId = data.activeWarehouse.id,
                            onDismiss = { viewModel.setShowWarehouseDialog(false) },
                            onSwitchWarehouse = viewModel::switchWarehouse,
                            onCreateWarehouse = viewModel::createWarehouse,
                            onJoinWarehouse = viewModel::requestJoinWarehouse
                        )
                    }
                }
            }

            confirmDialog?.let { req ->
                BulkConfirmDialog(
                    request = req,
                    onDismiss = viewModel::dismissConfirmDialog
                )
            }
        }
    }
}

@Composable
private fun TopShellHeader(
    data: BulkDashboardData,
    roleMode: WorkspaceRoleMode,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onToggleRoleMode: () -> Unit,
    onOpenWarehouseSwitcher: () -> Unit,
    onResetData: () -> Unit,
    onSignOut: () -> Unit,
) {
    val semanticColors = LocalBulkSemanticColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenWarehouseSwitcher)
                        .padding(vertical = 2.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_bulk_handling_logo_1797054562063),
                        contentDescription = stringResource(R.string.app_name),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(9.dp))
                    )
                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            LiveSyncPill()
                        }
                        Text(
                            text = "${data.activeWarehouse.name} • ${data.activeWarehouse.joinCode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (data.isWarehouseAdmin) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (roleMode == WorkspaceRoleMode.ADMIN) semanticColors.amberContainer
                            else MaterialTheme.colorScheme.primaryContainer,
                            border = BorderStroke(
                                1.dp,
                                if (roleMode == WorkspaceRoleMode.ADMIN) semanticColors.amber
                                else MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onToggleRoleMode)
                                .testTag("header_role_switch_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = stringResource(R.string.action_switch_role),
                                    tint = if (roleMode == WorkspaceRoleMode.ADMIN) semanticColors.onAmberContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (roleMode == WorkspaceRoleMode.ADMIN) "ADMIN" else "USER",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (roleMode == WorkspaceRoleMode.ADMIN) semanticColors.onAmberContainer
                                    else MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    } else {
                        MonoBadge(
                            text = "USER",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("header_theme_toggle")
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = stringResource(R.string.action_toggle_theme),
                            tint = if (isDarkTheme) semanticColors.amber else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (data.isWarehouseAdmin) {
                        IconButton(
                            onClick = onResetData,
                            modifier = Modifier.testTag("header_reset_data_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = stringResource(R.string.action_reset_data),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(
                        onClick = onSignOut,
                        modifier = Modifier.testTag("header_sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = stringResource(R.string.action_sign_out),
                            tint = semanticColors.rose
                        )
                    }
                }
            }
            HorizontalDivider(color = semanticColors.cardBorder)
        }
    }
}

@Composable
private fun IconGridMenuBar(
    roleMode: WorkspaceRoleMode,
    activeUserTab: UserTab,
    activeAdminTab: AdminTab,
    inboundPendingCount: Int,
    pendingJoinCount: Int,
    onSelectUserTab: (UserTab) -> Unit,
    onSelectAdminTab: (AdminTab) -> Unit,
) {
    val semanticColors = LocalBulkSemanticColors.current
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            if (roleMode == WorkspaceRoleMode.USER) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconGridTabCard(
                        label = "Stock",
                        icon = Icons.Rounded.Warehouse,
                        selected = activeUserTab == UserTab.STOCK,
                        badgeCount = 0,
                        onClick = { onSelectUserTab(UserTab.STOCK) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("utab_stock")
                    )
                    IconGridTabCard(
                        label = "Inbound",
                        icon = Icons.Rounded.ArrowDownward,
                        selected = activeUserTab == UserTab.INBOUND,
                        badgeCount = inboundPendingCount,
                        onClick = { onSelectUserTab(UserTab.INBOUND) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("utab_inbound")
                    )
                    IconGridTabCard(
                        label = "Outbound",
                        icon = Icons.Rounded.ArrowUpward,
                        selected = activeUserTab == UserTab.OUTBOUND,
                        badgeCount = 0,
                        onClick = { onSelectUserTab(UserTab.OUTBOUND) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("utab_outbound")
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconGridTabCard(
                        label = "Uploads",
                        icon = Icons.Rounded.UploadFile,
                        selected = activeAdminTab == AdminTab.UPLOADS,
                        badgeCount = 0,
                        onClick = { onSelectAdminTab(AdminTab.UPLOADS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("atab_uploads")
                    )
                    IconGridTabCard(
                        label = "Reports",
                        icon = Icons.Rounded.Description,
                        selected = activeAdminTab == AdminTab.REPORTS,
                        badgeCount = 0,
                        onClick = { onSelectAdminTab(AdminTab.REPORTS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("atab_reports")
                    )
                    IconGridTabCard(
                        label = "Live Stock",
                        icon = Icons.Rounded.Layers,
                        selected = activeAdminTab == AdminTab.LIVE_STOCK,
                        badgeCount = 0,
                        onClick = { onSelectAdminTab(AdminTab.LIVE_STOCK) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("atab_livestock")
                    )
                    IconGridTabCard(
                        label = "Users",
                        icon = Icons.Rounded.Groups,
                        selected = activeAdminTab == AdminTab.USERS,
                        badgeCount = pendingJoinCount,
                        onClick = { onSelectAdminTab(AdminTab.USERS) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("atab_users")
                    )
                }
            }
            HorizontalDivider(color = semanticColors.cardBorder)
        }
    }
}

@Composable
private fun IconGridTabCard(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val semanticColors = LocalBulkSemanticColors.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else semanticColors.cardBorder
        ),
        modifier = modifier
            .height(62.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (badgeCount > 0) {
                BadgedBox(
                    badge = {
                        Badge(
                            containerColor = if (selected) Color.White else MaterialTheme.colorScheme.primary,
                            contentColor = if (selected) MaterialTheme.colorScheme.primary else Color.White
                        ) {
                            Text(badgeCount.toString())
                        }
                    }
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AdaptiveSideRail(
    roleMode: WorkspaceRoleMode,
    activeUserTab: UserTab,
    activeAdminTab: AdminTab,
    inboundPendingCount: Int,
    pendingJoinCount: Int,
    onSelectUserTab: (UserTab) -> Unit,
    onSelectAdminTab: (AdminTab) -> Unit,
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxHeight()
    ) {
        if (roleMode == WorkspaceRoleMode.USER) {
            NavigationRailItem(
                selected = activeUserTab == UserTab.STOCK,
                onClick = { onSelectUserTab(UserTab.STOCK) },
                icon = { Icon(Icons.Rounded.Warehouse, contentDescription = "Stock") },
                label = { Text("Stock") }
            )
            NavigationRailItem(
                selected = activeUserTab == UserTab.INBOUND,
                onClick = { onSelectUserTab(UserTab.INBOUND) },
                icon = {
                    if (inboundPendingCount > 0) {
                        BadgedBox(badge = { Badge { Text(inboundPendingCount.toString()) } }) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = "Inbound")
                        }
                    } else {
                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Inbound")
                    }
                },
                label = { Text("Inbound") }
            )
            NavigationRailItem(
                selected = activeUserTab == UserTab.OUTBOUND,
                onClick = { onSelectUserTab(UserTab.OUTBOUND) },
                icon = { Icon(Icons.Rounded.ArrowUpward, contentDescription = "Outbound") },
                label = { Text("Outbound") }
            )
        } else {
            NavigationRailItem(
                selected = activeAdminTab == AdminTab.UPLOADS,
                onClick = { onSelectAdminTab(AdminTab.UPLOADS) },
                icon = { Icon(Icons.Rounded.UploadFile, contentDescription = "Uploads") },
                label = { Text("Uploads") }
            )
            NavigationRailItem(
                selected = activeAdminTab == AdminTab.REPORTS,
                onClick = { onSelectAdminTab(AdminTab.REPORTS) },
                icon = { Icon(Icons.Rounded.Description, contentDescription = "Reports") },
                label = { Text("Reports") }
            )
            NavigationRailItem(
                selected = activeAdminTab == AdminTab.LIVE_STOCK,
                onClick = { onSelectAdminTab(AdminTab.LIVE_STOCK) },
                icon = { Icon(Icons.Rounded.Layers, contentDescription = "Live Stock") },
                label = { Text("Stock") }
            )
            NavigationRailItem(
                selected = activeAdminTab == AdminTab.USERS,
                onClick = { onSelectAdminTab(AdminTab.USERS) },
                icon = {
                    if (pendingJoinCount > 0) {
                        BadgedBox(badge = { Badge { Text(pendingJoinCount.toString()) } }) {
                            Icon(Icons.Rounded.Groups, contentDescription = "Users")
                        }
                    } else {
                        Icon(Icons.Rounded.Groups, contentDescription = "Users")
                    }
                },
                label = { Text("Users") }
            )
        }
    }
}
