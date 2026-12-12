package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdminTab
import com.example.data.ArrivalBatch
import com.example.data.BulkHandlingRepository
import com.example.data.CsvParser
import com.example.data.JoinRequest
import com.example.data.LiveStockItem
import com.example.data.LocationMaster
import com.example.data.OperatorProfile
import com.example.data.ParsedArrivalRow
import com.example.data.ParsedLiveStockRow
import com.example.data.QuickPickCatalogItem
import com.example.data.ReportTypeFilter
import com.example.data.StockTransaction
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.UserTab
import com.example.data.Warehouse
import com.example.data.WarehouseMember
import com.example.data.WorkspaceRoleMode
import com.example.data.extractFirestoreRootError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ConfirmDialogRequest(
    val title: String,
    val message: String,
    val details: List<Pair<String, String>>,
    val isDestructive: Boolean = false,
    val isPositive: Boolean = false,
    val onConfirm: () -> Unit,
)

data class StockEntryDialogState(
    val editStockId: String? = null,
    val presetLocation: String = "",
    val partNumber: String = "",
    val description: String = "",
    val wdr: String = "",
    val expireDate: String = "",
    val quantity: String = "",
)

data class BulkDashboardData(
    val activeWarehouse: Warehouse,
    val warehouses: List<Warehouse>,
    val isWarehouseAdmin: Boolean,
    val activeOperatorLabel: String,
    val locations: List<LocationMaster>,
    val arrivals: List<ArrivalBatch>,
    val liveStock: List<LiveStockItem>,
    val transactions: List<StockTransaction>,
    val members: List<WarehouseMember>,
    val operators: List<OperatorProfile>,
    val pendingJoinRequests: List<JoinRequest>,
    val quickPickCatalog: List<QuickPickCatalogItem>,
)

@OptIn(ExperimentalCoroutinesApi::class)
class BulkHandlingViewModel(
    private val repository: BulkHandlingRepository,
    val currentUserId: String,
    val currentUserName: String,
    val currentUserEmail: String?,
) : ViewModel() {

    private val _toastEvents = MutableSharedFlow<Pair<String, Boolean>>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<Pair<String, Boolean>> = _toastEvents.asSharedFlow()

    private val _roleMode = MutableStateFlow(WorkspaceRoleMode.USER)
    val roleMode: StateFlow<WorkspaceRoleMode> = _roleMode.asStateFlow()

    private val _activeUserTab = MutableStateFlow(UserTab.STOCK)
    val activeUserTab: StateFlow<UserTab> = _activeUserTab.asStateFlow()

    private val _activeAdminTab = MutableStateFlow(AdminTab.UPLOADS)
    val activeAdminTab: StateFlow<AdminTab> = _activeAdminTab.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _confirmDialog = MutableStateFlow<ConfirmDialogRequest?>(null)
    val confirmDialog: StateFlow<ConfirmDialogRequest?> = _confirmDialog.asStateFlow()

    private val _stockEntryDialog = MutableStateFlow<StockEntryDialogState?>(null)
    val stockEntryDialog: StateFlow<StockEntryDialogState?> = _stockEntryDialog.asStateFlow()

    private val _editReportTarget = MutableStateFlow<StockTransaction?>(null)
    val editReportTarget: StateFlow<StockTransaction?> = _editReportTarget.asStateFlow()

    private val _showWarehouseDialog = MutableStateFlow(false)
    val showWarehouseDialog: StateFlow<Boolean> = _showWarehouseDialog.asStateFlow()

    // Filter states
    private val _selectedStockLocation = MutableStateFlow("")
    val selectedStockLocation: StateFlow<String> = _selectedStockLocation.asStateFlow()

    private val _stockSearchQuery = MutableStateFlow("")
    val stockSearchQuery: StateFlow<String> = _stockSearchQuery.asStateFlow()

    private val _inboundSearchQuery = MutableStateFlow("")
    val inboundSearchQuery: StateFlow<String> = _inboundSearchQuery.asStateFlow()

    private val _outboundSearchQuery = MutableStateFlow("")
    val outboundSearchQuery: StateFlow<String> = _outboundSearchQuery.asStateFlow()

    private val _reportFilter = MutableStateFlow(ReportTypeFilter.ALL)
    val reportFilter: StateFlow<ReportTypeFilter> = _reportFilter.asStateFlow()

    private val _reportSearchQuery = MutableStateFlow("")
    val reportSearchQuery: StateFlow<String> = _reportSearchQuery.asStateFlow()

    private val _adminStockSearchQuery = MutableStateFlow("")
    val adminStockSearchQuery: StateFlow<String> = _adminStockSearchQuery.asStateFlow()

    private val _bootstrapError = MutableStateFlow<String?>(null)

    private val userProfileFlow: Flow<UserProfile?> = repository.observeUserProfile(currentUserId)
    private val warehousesFlow: Flow<List<Warehouse>> = repository.observeWarehouses(currentUserId)

    val dashboardState: StateFlow<UiState<BulkDashboardData>> = combine(
        userProfileFlow,
        warehousesFlow,
        _bootstrapError
    ) { profile, warehouses, bootErr ->
        Triple(profile, warehouses, bootErr)
    }.flatMapLatest { (profile, warehouses, bootErr) ->
        if (bootErr != null) {
            flowOf(UiState.Error(bootErr))
        } else {
            val activeWarehouse = warehouses.firstOrNull { it.id == profile?.activeWarehouseId }
                ?: warehouses.firstOrNull()
            if (activeWarehouse == null) {
                flowOf(UiState.Loading)
            } else {
                val isAdmin = currentUserId in activeWarehouse.adminUids
                val baseStreams = combine(
                    repository.observeLocations(activeWarehouse.id, currentUserId),
                    repository.observeArrivals(activeWarehouse.id, currentUserId),
                    repository.observeLiveStock(activeWarehouse.id, currentUserId),
                    repository.observeTransactions(activeWarehouse.id, currentUserId),
                    repository.observeMembers(activeWarehouse.id, currentUserId),
                ) { locs, arrivals, stock, txs, members ->
                    SubcollectionBundle(locs, arrivals, stock, txs, members)
                }

                val joinReqFlow = if (isAdmin) {
                    repository.observeJoinRequests(activeWarehouse.id, currentUserId)
                } else {
                    flowOf(emptyList())
                }

                combine(
                    baseStreams,
                    repository.observeOperators(activeWarehouse.id, currentUserId),
                    joinReqFlow
                ) { bundle, operators, joinReqs ->
                    val operatorLabel = profile?.activeOperatorName?.takeIf { it.isNotBlank() }
                        ?: currentUserName.ifBlank { "Operator" }

                    val seenKeys = mutableSetOf<String>()
                    val catalog = buildList {
                        bundle.arrivals.forEach { item ->
                            val k = "${item.partNumber}|${item.wdr}|${item.expireDate}"
                            if (seenKeys.add(k)) {
                                add(QuickPickCatalogItem(item.partNumber, item.description, item.wdr, item.expireDate))
                            }
                        }
                        bundle.liveStock.forEach { item ->
                            val k = "${item.partNumber}|${item.wdr}|${item.expireDate}"
                            if (seenKeys.add(k)) {
                                add(QuickPickCatalogItem(item.partNumber, item.description, item.wdr, item.expireDate))
                            }
                        }
                    }

                    UiState.Success(
                        BulkDashboardData(
                            activeWarehouse = activeWarehouse,
                            warehouses = warehouses,
                            isWarehouseAdmin = isAdmin,
                            activeOperatorLabel = operatorLabel,
                            locations = bundle.locations,
                            arrivals = bundle.arrivals,
                            liveStock = bundle.liveStock,
                            transactions = bundle.transactions,
                            members = bundle.members,
                            operators = operators,
                            pendingJoinRequests = joinReqs,
                            quickPickCatalog = catalog,
                        )
                    ) as UiState<BulkDashboardData>
                }
            }
        }
    }.catch { error ->
        val root = extractFirestoreRootError(error) ?: throw error
        Log.w(TAG, "Error observing Bulk Handling dashboard", root)
        emit(UiState.Error(root.message ?: "Failed to sync warehouse data"))
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = UiState.Loading
    )

    init {
        bootstrap()
    }

    fun bootstrap() {
        viewModelScope.launch {
            _bootstrapError.value = null
            val res = repository.bootstrapSession(currentUserName, currentUserEmail)
            res.onFailure { err ->
                _bootstrapError.value = err.message ?: "Failed to initialize warehouse session"
            }
        }
    }

    private fun currentData(): BulkDashboardData? = (dashboardState.value as? UiState.Success)?.data

    fun emitToast(message: String, isError: Boolean = false) {
        _toastEvents.tryEmit(message to isError)
    }

    // Navigation & Filters
    fun setRoleMode(mode: WorkspaceRoleMode) {
        val data = currentData()
        if (mode == WorkspaceRoleMode.ADMIN && data?.isWarehouseAdmin != true) {
            emitToast("Admin access required", isError = true)
            return
        }
        _roleMode.value = mode
    }

    fun selectUserTab(tab: UserTab) {
        _activeUserTab.value = tab
    }

    fun selectAdminTab(tab: AdminTab) {
        _activeAdminTab.value = tab
    }

    fun setSelectedStockLocation(loc: String) {
        _selectedStockLocation.value = loc.uppercase()
    }

    fun setStockSearchQuery(query: String) {
        _stockSearchQuery.value = query
    }

    fun setInboundSearchQuery(query: String) {
        _inboundSearchQuery.value = query
    }

    fun setOutboundSearchQuery(query: String) {
        _outboundSearchQuery.value = query
    }

    fun setReportFilter(filter: ReportTypeFilter) {
        _reportFilter.value = filter
    }

    fun setReportSearchQuery(query: String) {
        _reportSearchQuery.value = query
    }

    fun setAdminStockSearchQuery(query: String) {
        _adminStockSearchQuery.value = query
    }

    // Dialog controls
    fun showConfirmDialog(request: ConfirmDialogRequest) {
        _confirmDialog.value = request
    }

    fun dismissConfirmDialog() {
        _confirmDialog.value = null
    }

    fun openAddStockDialog(presetLocation: String = "") {
        _stockEntryDialog.value = StockEntryDialogState(
            editStockId = null,
            presetLocation = presetLocation.ifBlank { _selectedStockLocation.value }
        )
    }

    fun openEditStockDialog(item: LiveStockItem) {
        _stockEntryDialog.value = StockEntryDialogState(
            editStockId = item.id,
            presetLocation = item.location,
            partNumber = item.partNumber,
            description = item.description,
            wdr = item.wdr,
            expireDate = item.expireDate,
            quantity = item.quantity.toString()
        )
    }

    fun dismissStockEntryDialog() {
        _stockEntryDialog.value = null
    }

    fun openEditReportDialog(tx: StockTransaction) {
        _editReportTarget.value = tx
    }

    fun dismissEditReportDialog() {
        _editReportTarget.value = null
    }

    fun setShowWarehouseDialog(show: Boolean) {
        _showWarehouseDialog.value = show
    }

    // =========================================================================
    // ACTIONS
    // =========================================================================

    fun switchWarehouse(warehouseId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            repository.setActiveWarehouse(warehouseId)
                .onSuccess {
                    _roleMode.value = WorkspaceRoleMode.USER
                    _selectedStockLocation.value = ""
                    setShowWarehouseDialog(false)
                    emitToast("Switched live warehouse")
                }
                .onFailure { emitToast(it.message ?: "Failed to switch warehouse", true) }
            _isBusy.value = false
        }
    }

    fun createWarehouse(name: String) {
        if (name.isBlank()) {
            emitToast("Enter a warehouse name", true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.createWarehouse(name, currentUserName)
                .onSuccess {
                    setShowWarehouseDialog(false)
                    emitToast("Warehouse created")
                }
                .onFailure { emitToast(it.message ?: "Failed to create warehouse", true) }
            _isBusy.value = false
        }
    }

    fun requestJoinWarehouse(code: String) {
        if (code.isBlank()) {
            emitToast("Enter a warehouse join code", true)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.requestJoinWarehouse(code, currentUserName)
                .onSuccess { whName ->
                    setShowWarehouseDialog(false)
                    emitToast("Join request sent to $whName. Ask Admin to approve.")
                }
                .onFailure { emitToast(it.message ?: "Join request failed", true) }
            _isBusy.value = false
        }
    }

    fun setActiveOperatorLabel(label: String) {
        viewModelScope.launch {
            repository.setActiveOperatorName(label)
                .onSuccess { emitToast("Operator tag set to $label") }
                .onFailure { emitToast(it.message ?: "Failed to update operator tag", true) }
        }
    }

    fun promptSaveStockEntry(
        editStockId: String?,
        location: String,
        partNumber: String,
        description: String,
        wdr: String,
        expireDate: String,
        qtyText: String
    ) {
        val data = currentData() ?: return
        val qty = qtyText.trim().toLongOrNull()
        val cleanLoc = location.trim().uppercase()
        val cleanPart = partNumber.trim().uppercase()
        val cleanDesc = description.trim()
        val cleanWdr = wdr.trim().uppercase()
        val cleanExp = expireDate.trim()

        if (cleanLoc.isEmpty() || cleanPart.isEmpty() || cleanDesc.isEmpty() || cleanWdr.isEmpty()) {
            emitToast("Fill in all required fields", true)
            return
        }
        if (!CsvParser.isValidIsoDate(cleanExp)) {
            emitToast("Expire Date must be YYYY-MM-DD", true)
            return
        }
        if (qty == null || qty <= 0L) {
            emitToast("Enter a valid positive quantity", true)
            return
        }

        val isEdit = !editStockId.isNullOrBlank()
        showConfirmDialog(
            ConfirmDialogRequest(
                title = if (isEdit) "Confirm Stock Edit" else "Confirm Add New Product",
                message = if (isEdit) "Save changes to this Live Stock item?" else "Add this product to Live Stock?",
                details = listOf(
                    "Location" to cleanLoc,
                    "Part No" to cleanPart,
                    "Description" to cleanDesc,
                    "WDR" to cleanWdr,
                    "Expire Date" to cleanExp,
                    "Quantity" to qty.toString(),
                    "User ID" to data.activeOperatorLabel
                ),
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.addOrEditLiveStock(
                            warehouse = data.activeWarehouse,
                            existingLocations = data.locations,
                            existingLiveStock = data.liveStock,
                            editStockId = editStockId,
                            location = cleanLoc,
                            partNumber = cleanPart,
                            description = cleanDesc,
                            wdr = cleanWdr,
                            expireDate = cleanExp,
                            quantity = qty,
                            operatorId = data.activeOperatorLabel
                        ).onSuccess {
                            dismissStockEntryDialog()
                            emitToast(if (isEdit) "Live Stock updated" else "Added $qty to $cleanLoc")
                        }.onFailure {
                            emitToast(it.message ?: "Failed to save stock", true)
                        }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptDeleteLiveStock(item: LiveStockItem) {
        val data = currentData() ?: return
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Remove Live Stock",
                message = "Remove this stock entry from Live Stock?",
                details = listOf(
                    "Location" to item.location,
                    "Part No" to item.partNumber,
                    "WDR" to item.wdr,
                    "Quantity" to item.quantity.toString()
                ),
                isDestructive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.deleteLiveStock(data.activeWarehouse.id, item.id)
                            .onSuccess { emitToast("Stock item removed") }
                            .onFailure { emitToast(it.message ?: "Failed to delete stock", true) }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptInboundPutaway(
        arrival: ArrivalBatch,
        editedWdr: String,
        editedExpire: String,
        qtyText: String,
        toLocation: String
    ) {
        val data = currentData() ?: return
        val cleanWdr = editedWdr.trim().uppercase()
        val cleanExp = editedExpire.trim()
        val cleanLoc = toLocation.trim().uppercase()
        val qty = qtyText.trim().toLongOrNull()

        if (cleanWdr.isEmpty() || !CsvParser.isValidIsoDate(cleanExp) || cleanLoc.isEmpty() ||
            qty == null || qty <= 0L || qty > arrival.quantity
        ) {
            emitToast("Enter valid WDR, Expire (YYYY-MM-DD), Qty (1..${arrival.quantity}), and Location", true)
            return
        }

        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Confirm Inbound",
                message = "Move quantity from Arrival to Live Stock?",
                details = listOf(
                    "Part No" to arrival.partNumber,
                    "Description" to arrival.description,
                    "WDR" to cleanWdr,
                    "Expire Date" to cleanExp,
                    "Quantity" to qty.toString(),
                    "Location" to cleanLoc,
                    "User ID" to data.activeOperatorLabel
                ),
                isPositive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.confirmInboundPutaway(
                            warehouse = data.activeWarehouse,
                            arrival = arrival,
                            existingLocations = data.locations,
                            existingLiveStock = data.liveStock,
                            editedWdr = cleanWdr,
                            editedExpireDate = cleanExp,
                            putawayQty = qty,
                            toLocation = cleanLoc,
                            operatorId = data.activeOperatorLabel
                        ).onSuccess {
                            emitToast("Inbound $qty -> $cleanLoc")
                        }.onFailure {
                            emitToast(it.message ?: "Inbound putaway failed", true)
                        }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptOutboundDispatch(stockItem: LiveStockItem, outQtyText: String) {
        val data = currentData() ?: return
        val qty = outQtyText.trim().toLongOrNull()
        if (qty == null || qty <= 0L || qty > stockItem.quantity) {
            emitToast("Enter valid outgoing quantity (1..${stockItem.quantity})", true)
            return
        }

        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Confirm Outbound",
                message = "Deduct quantity from Live Stock?",
                details = listOf(
                    "Location" to stockItem.location,
                    "Part No" to stockItem.partNumber,
                    "Description" to stockItem.description,
                    "WDR" to stockItem.wdr,
                    "Expire Date" to stockItem.expireDate,
                    "Out Qty" to qty.toString(),
                    "User ID" to data.activeOperatorLabel
                ),
                isDestructive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.confirmOutboundDispatch(
                            warehouse = data.activeWarehouse,
                            stockItem = stockItem,
                            outQty = qty,
                            operatorId = data.activeOperatorLabel
                        ).onSuccess {
                            emitToast("Outbound $qty from ${stockItem.location}")
                        }.onFailure {
                            emitToast(it.message ?: "Outbound failed", true)
                        }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptImportLocationsCsv(rawText: String, onSuccessClear: () -> Unit = {}) {
        val data = currentData() ?: return
        val existingSet = data.locations.map { it.code.uppercase() }.toSet()
        val newCodes = CsvParser.parseLocations(rawText, existingSet)
        if (newCodes.isEmpty()) {
            emitToast("No new locations found in CSV", true)
            return
        }
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Confirm Location Upload",
                message = "Add these locations to Location Master?",
                details = listOf("New Locations" to newCodes.size.toString()),
                isPositive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.uploadLocations(data.activeWarehouse, newCodes)
                            .onSuccess { count ->
                                onSuccessClear()
                                emitToast("Added $count locations")
                            }
                            .onFailure { emitToast(it.message ?: "Upload failed", true) }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptDeleteLocation(location: LocationMaster) {
        val data = currentData() ?: return
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Remove Location",
                message = "Remove '${location.code}' from Location Master?",
                details = listOf("Location" to location.code),
                isDestructive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.deleteLocation(data.activeWarehouse.id, location.id)
                            .onSuccess { emitToast("Removed location ${location.code}") }
                            .onFailure { emitToast(it.message ?: "Failed to remove location", true) }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptImportArrivalsCsv(rawText: String, onSuccessClear: () -> Unit = {}) {
        val data = currentData() ?: return
        val parsed: List<ParsedArrivalRow> = CsvParser.parseArrivals(rawText)
        if (parsed.isEmpty()) {
            emitToast("Invalid Arrival CSV format. Expected: PartNo, Description, WDR, YYYY-MM-DD, Qty", true)
            return
        }
        val totalQty = parsed.sumOf { it.quantity }
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Confirm Arrival Upload",
                message = "Add these lines to Arrival Report?",
                details = listOf(
                    "Lines" to parsed.size.toString(),
                    "Total Qty" to totalQty.toString()
                ),
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.uploadArrivals(data.activeWarehouse, parsed)
                            .onSuccess { count ->
                                onSuccessClear()
                                emitToast("Uploaded $count arrival lines")
                            }
                            .onFailure { emitToast(it.message ?: "Arrival upload failed", true) }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptClearArrivals() {
        val data = currentData() ?: return
        if (data.arrivals.isEmpty()) {
            emitToast("Arrival transit list is already empty")
            return
        }
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Clear Arrival Report",
                message = "Clear pending Arrival transit list only? Live Stock and Reports will be kept.",
                details = listOf("Pending Arrival Lines" to data.arrivals.size.toString()),
                isDestructive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.clearArrivals(data.activeWarehouse.id, data.arrivals)
                            .onSuccess { emitToast("Arrival transit cleared") }
                            .onFailure { emitToast(it.message ?: "Failed to clear arrivals", true) }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptImportLiveStockCsv(rawText: String, onSuccessClear: () -> Unit = {}) {
        val data = currentData() ?: return
        val parsed: List<ParsedLiveStockRow> = CsvParser.parseLiveStock(rawText)
        if (parsed.isEmpty()) {
            emitToast("Invalid Live Stock CSV. Expected: Location, PartNo, Description, WDR, YYYY-MM-DD, Qty", true)
            return
        }
        val totalQty = parsed.sumOf { it.quantity }
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Confirm Live Stock CSV",
                message = "Import these rows into Live Stock?",
                details = listOf(
                    "Rows" to parsed.size.toString(),
                    "Total Qty" to totalQty.toString()
                ),
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.uploadLiveStockCsv(
                            warehouse = data.activeWarehouse,
                            existingLocations = data.locations,
                            existingLiveStock = data.liveStock,
                            rows = parsed,
                            operatorId = data.activeOperatorLabel
                        ).onSuccess { count ->
                            onSuccessClear()
                            emitToast("Imported $count stock rows")
                        }.onFailure {
                            emitToast(it.message ?: "Live stock upload failed", true)
                        }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptSaveEditedTransaction(
        tx: StockTransaction,
        partNumber: String,
        description: String,
        wdr: String,
        expireDate: String,
        qtyText: String,
        location: String
    ) {
        val data = currentData() ?: return
        val qty = qtyText.trim().toLongOrNull()
        val cleanPart = partNumber.trim().uppercase()
        val cleanDesc = description.trim()
        val cleanWdr = wdr.trim().uppercase()
        val cleanExp = expireDate.trim()
        val cleanLoc = location.trim().uppercase()

        if (cleanPart.isEmpty() || cleanDesc.isEmpty() || cleanWdr.isEmpty() ||
            !CsvParser.isValidIsoDate(cleanExp) || cleanLoc.isEmpty() || qty == null || qty <= 0L
        ) {
            emitToast("Enter valid report values", true)
            return
        }

        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Confirm Report Edit",
                message = "Update transaction record and adjust Live Stock automatically?",
                details = listOf(
                    "Type" to tx.type,
                    "Part No" to cleanPart,
                    "WDR" to cleanWdr,
                    "Expire Date" to cleanExp,
                    "Quantity" to qty.toString(),
                    "Location" to cleanLoc
                ),
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.editTransactionWithStockAdjustment(
                            warehouse = data.activeWarehouse,
                            tx = tx,
                            existingLocations = data.locations,
                            existingLiveStock = data.liveStock,
                            newPart = cleanPart,
                            newDesc = cleanDesc,
                            newWdr = cleanWdr,
                            newExpire = cleanExp,
                            newQty = qty,
                            newLoc = cleanLoc
                        ).onSuccess {
                            dismissEditReportDialog()
                            emitToast("Report updated & Live Stock adjusted")
                        }.onFailure {
                            emitToast(it.message ?: "Failed to update report", true)
                        }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptRemoveTransaction(tx: StockTransaction) {
        val data = currentData() ?: return
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Remove Transaction Record",
                message = "Remove this transaction record and reverse its Live Stock effect?",
                details = listOf(
                    "Type" to tx.type,
                    "Part No" to tx.partNumber,
                    "WDR" to tx.wdr,
                    "Quantity" to tx.quantity.toString(),
                    "Location" to tx.location,
                    "User ID" to tx.operatorId
                ),
                isDestructive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.removeTransactionWithStockReversal(
                            warehouse = data.activeWarehouse,
                            tx = tx,
                            existingLiveStock = data.liveStock
                        ).onSuccess {
                            emitToast("Transaction removed & stock reversed")
                        }.onFailure {
                            emitToast(it.message ?: "Failed to remove transaction", true)
                        }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptResetOperationalData() {
        val data = currentData() ?: return
        if (!data.isWarehouseAdmin) {
            emitToast("Only Warehouse Admins can reset operational data", true)
            return
        }
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Confirm Reset Data",
                message = "Clear all locations, arrival items, live stock, and transaction history? Team members and warehouse code are kept.",
                details = listOf(
                    "Locations" to data.locations.size.toString(),
                    "Arrival Lines" to data.arrivals.size.toString(),
                    "Live Stock Rows" to data.liveStock.size.toString(),
                    "Transactions" to data.transactions.size.toString()
                ),
                isDestructive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.resetOperationalData(
                            warehouseId = data.activeWarehouse.id,
                            locations = data.locations,
                            arrivals = data.arrivals,
                            liveStock = data.liveStock,
                            transactions = data.transactions
                        ).onSuccess {
                            emitToast("All operational data cleared")
                        }.onFailure {
                            emitToast(it.message ?: "Reset failed", true)
                        }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    // Team & Operator Profile actions
    fun approveJoinRequest(request: JoinRequest, grantAdmin: Boolean) {
        val data = currentData() ?: return
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Approve Team Member",
                message = "Grant ${request.displayName} live sync access to ${data.activeWarehouse.name}?",
                details = listOf(
                    "Member" to request.displayName,
                    "Role" to if (grantAdmin) "ADMIN" else "USER"
                ),
                isPositive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.approveJoinRequest(data.activeWarehouse, request, grantAdmin)
                            .onSuccess { emitToast("${request.displayName} joined live sync") }
                            .onFailure { emitToast(it.message ?: "Approval failed", true) }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun rejectJoinRequest(request: JoinRequest) {
        val data = currentData() ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.rejectJoinRequest(data.activeWarehouse.id, request.requesterUid)
                .onSuccess { emitToast("Join request rejected") }
                .onFailure { emitToast(it.message ?: "Reject failed", true) }
            _isBusy.value = false
        }
    }

    fun toggleMemberAdminRole(member: WarehouseMember) {
        val data = currentData() ?: return
        val promote = member.role != "ADMIN"
        showConfirmDialog(
            ConfirmDialogRequest(
                title = if (promote) "Promote to Admin" else "Set as Operator",
                message = "Update role for ${member.displayName}?",
                details = listOf(
                    "Member" to member.displayName,
                    "New Role" to if (promote) "ADMIN" else "USER"
                ),
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.updateMemberRole(data.activeWarehouse, member, promote)
                            .onSuccess { emitToast("Member role updated") }
                            .onFailure { emitToast(it.message ?: "Role update failed", true) }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptRemoveMember(member: WarehouseMember) {
        val data = currentData() ?: return
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Remove Team Member",
                message = "Revoke live sync access for ${member.displayName}?",
                details = listOf("Member" to member.displayName),
                isDestructive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.removeMember(data.activeWarehouse, member.memberUid)
                            .onSuccess { emitToast("${member.displayName} removed") }
                            .onFailure { emitToast(it.message ?: "Failed to remove member", true) }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptAddOperator(fullName: String, operatorCode: String, onSuccessClear: () -> Unit) {
        val data = currentData() ?: return
        val cleanName = fullName.trim()
        val cleanCode = operatorCode.trim().uppercase()
        if (cleanName.isEmpty() || cleanCode.isEmpty()) {
            emitToast("Enter Full Name and Operator ID", true)
            return
        }
        if (data.operators.any { it.operatorCode.equals(cleanCode, ignoreCase = true) }) {
            emitToast("Operator ID already exists", true)
            return
        }
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Confirm Create Operator",
                message = "Add this operator profile for shift tagging?",
                details = listOf(
                    "Full Name" to cleanName,
                    "Operator ID" to cleanCode
                ),
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.addOperatorProfile(data.activeWarehouse, cleanName, cleanCode)
                            .onSuccess {
                                onSuccessClear()
                                emitToast("Operator $cleanCode added")
                            }
                            .onFailure { emitToast(it.message ?: "Failed to add operator", true) }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    fun promptDeleteOperator(operator: OperatorProfile) {
        val data = currentData() ?: return
        showConfirmDialog(
            ConfirmDialogRequest(
                title = "Remove Operator",
                message = "Delete this operator profile?",
                details = listOf(
                    "Operator ID" to operator.operatorCode,
                    "Name" to operator.fullName
                ),
                isDestructive = true,
                onConfirm = {
                    viewModelScope.launch {
                        _isBusy.value = true
                        repository.deleteOperatorProfile(data.activeWarehouse.id, operator.id)
                            .onSuccess { emitToast("Operator removed") }
                            .onFailure { emitToast(it.message ?: "Failed to remove operator", true) }
                        _isBusy.value = false
                    }
                }
            )
        )
    }

    private data class SubcollectionBundle(
        val locations: List<LocationMaster>,
        val arrivals: List<ArrivalBatch>,
        val liveStock: List<LiveStockItem>,
        val transactions: List<StockTransaction>,
        val members: List<WarehouseMember>,
    )

    private companion object {
        const val TAG = "BulkHandlingVM"
    }
}
