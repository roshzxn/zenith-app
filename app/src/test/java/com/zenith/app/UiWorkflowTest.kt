package com.zenith.app

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import com.zenith.app.data.models.CategoryEntity
import com.zenith.app.data.models.TransactionEntity
import com.zenith.app.data.models.TransactionType
import com.zenith.app.ui.components.*
import com.zenith.app.ui.screens.*
import com.zenith.app.ui.theme.CashFlowTheme
import com.zenith.app.ui.viewmodel.CashFlowUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UiWorkflowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testPaymentMethodDropdown() {
        var selectedMethod = "UPI"

        composeTestRule.setContent {
            CashFlowTheme {
                PaymentMethodDropdown(
                    selectedMethod = selectedMethod,
                    onMethodSelected = { selectedMethod = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("dropdown_payment_method").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("payment_option_Cash").performClick()
        composeTestRule.waitForIdle()
        assertTrue(selectedMethod == "Cash")
    }

    @Test
    fun testFloatingNavigationBarTabs() {
        val selectedTab = mutableStateOf(0)

        composeTestRule.setContent {
            CashFlowTheme {
                ZenithFloatingNavigationBar(
                    selectedTab = selectedTab.value,
                    onTabSelected = { selectedTab.value = it }
                )
            }
        }

        composeTestRule.onNodeWithTag("nav_transactions").performClick()
        composeTestRule.waitForIdle()
        assertTrue(selectedTab.value == 1)

        composeTestRule.onNodeWithTag("nav_budgets").performClick()
        composeTestRule.waitForIdle()
        assertTrue(selectedTab.value == 2)

        composeTestRule.onNodeWithTag("nav_analytics").performClick()
        composeTestRule.waitForIdle()
        assertTrue(selectedTab.value == 3)

        composeTestRule.onNodeWithTag("nav_profile").performClick()
        composeTestRule.waitForIdle()
        assertTrue(selectedTab.value == 4)

        composeTestRule.onNodeWithTag("nav_home").performClick()
        composeTestRule.waitForIdle()
        assertTrue(selectedTab.value == 0)
    }

    @Test
    fun testAddTransactionDialogButtons() {
        var dismissed = false

        composeTestRule.setContent {
            CashFlowTheme {
                AddTransactionDialog(
                    categories = emptyList(),
                    currencySymbol = "₹",
                    onDismiss = { dismissed = true },
                    onAdd = { _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithTag("type_income_button").performClick()
        composeTestRule.onNodeWithTag("type_expense_button").performClick()

        composeTestRule.onNodeWithTag("close_add_dialog").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun testHomeScreenInteractions() {
        var addOpened = false
        var profileOpened = false
        var activityOpened = false
        var syncTriggered = false

        composeTestRule.setContent {
            CashFlowTheme(isDarkMode = false, isOledBlack = false) {
                HomeScreen(
                    state = CashFlowUiState(),
                    totalIncome = 10000.0,
                    totalExpense = 2500.0,
                    netBalance = 7500.0,
                    onOpenAddTransaction = { addOpened = true },
                    onOpenVoiceAssistant = {},
                    onOpenReceiptScanner = {},
                    onDeleteTransaction = {},
                    onNavigateToActivity = { activityOpened = true },
                    onNavigateToProfile = { profileOpened = true },
                    onSyncNow = { syncTriggered = true }
                )
            }
        }

        composeTestRule.onNodeWithTag("btn_add_entry_header").performClick()
        assertTrue(addOpened)

        composeTestRule.onNodeWithTag("header_user_profile").performClick()
        assertTrue(profileOpened)

        composeTestRule.onNodeWithTag("btn_header_search").performClick()
        assertTrue(activityOpened)

        composeTestRule.onNodeWithTag("btn_header_sync").performClick()
        assertTrue(syncTriggered)
    }

    @Test
    fun testUpiQrScanModalDirectEntrySavesTransaction() {
        com.zenith.app.data.upi.UpiPaymentBus.clearPending()
        var savedTitle = ""
        var savedAmount = 0.0

        composeTestRule.setContent {
            CashFlowTheme {
                UpiQrScanModal(
                    currencySymbol = "₹",
                    onDismiss = {},
                    onSaveTransaction = { title, amount, _, _, _ ->
                        savedTitle = title
                        savedAmount = amount
                    }
                )
            }
        }

        composeTestRule.onNodeWithTag("upi_qr_scan_modal").assertExists()
        composeTestRule.onNodeWithTag("btn_launch_upi_chooser").assertExists()
        composeTestRule.onNodeWithTag("btn_enter_upi_directly").performScrollTo().performClick()
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("upi_expense_amount_input").performScrollTo().performTextInput("320")
        composeTestRule.onNodeWithTag("upi_expense_title_input").performScrollTo().performTextReplacement("Tea Stall")
        composeTestRule.onNodeWithTag("btn_save_upi_expense").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Tea Stall", savedTitle)
        assertEquals(320.0, savedAmount, 0.01)
    }

    @Test
    fun testActivityScreenUnifiedScrollAndDeduplicatedCategoriesInLightTheme() {
        val sampleTxs = (1..20).map { idx ->
            TransactionEntity(
                id = idx.toLong(),
                title = "Activity Item $idx",
                amount = 100.0 * idx,
                type = TransactionType.EXPENSE,
                category = "Shopping",
                categoryIconName = "ShoppingBag",
                dateMillis = System.currentTimeMillis() - idx * 60_000L
            )
        }
        val duplicateCategories = listOf(
            CategoryEntity(name = "Bills & Utilities", iconName = "Receipt", colorHex = "#06B6D4", type = TransactionType.EXPENSE),
            CategoryEntity(name = "Bills & Utilities", iconName = "Bolt", colorHex = "#0EA5E9", type = TransactionType.EXPENSE),
            CategoryEntity(name = "Shopping", iconName = "ShoppingBag", colorHex = "#F43F5E", type = TransactionType.EXPENSE)
        )

        composeTestRule.setContent {
            CashFlowTheme(isDarkMode = false, isOledBlack = false) {
                Box(modifier = Modifier.size(width = 390.dp, height = 780.dp)) {
                    TransactionsScreen(
                        state = CashFlowUiState(
                            transactions = sampleTxs,
                            categories = duplicateCategories
                        ),
                        onSearchQueryChange = {},
                        onFilterTypeChange = {},
                        onFilterCategoryChange = {},
                        onDeleteTransaction = {},
                        onOpenAddTransaction = {},
                        onOpenVoiceAssistant = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("fab_add_transaction").assertIsDisplayed()
        composeTestRule.onNodeWithText("All Categories").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Bills & Utilities").assertCountEquals(1)

        // Scroll the vertical Activity LazyColumn past the early filter headers to the bottom item
        composeTestRule
            .onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .performScrollToNode(hasText("Activity Item 20"))
        composeTestRule.waitForIdle()

        // Fixed header Add button remains anchored while category filters scroll out of the list viewport
        composeTestRule.onNodeWithTag("fab_add_transaction").assertIsDisplayed()
        val categoryNodes = composeTestRule.onAllNodesWithText("All Categories").fetchSemanticsNodes()
        assertTrue(categoryNodes.isEmpty() || categoryNodes.first().boundsInRoot.bottom <= 96f)
    }

    private fun fakeRegistryOwner(resultCode: Int, responseExtra: String?): ActivityResultRegistryOwner {
        val registry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(
                requestCode: Int,
                contract: ActivityResultContract<I, O>,
                input: I,
                options: ActivityOptionsCompat?
            ) {
                val data = responseExtra?.let { extra ->
                    Intent().putExtra("response", extra)
                }
                dispatchResult(requestCode, resultCode, data)
            }
        }
        return object : ActivityResultRegistryOwner {
            override val activityResultRegistry: ActivityResultRegistry = registry
        }
    }

    @Test
    fun testUpiFlowSecurityDeclineBlocksSaveAndOffersDirectAppFallback() {
        var savedCount = 0
        val owner = fakeRegistryOwner(
            Activity.RESULT_OK,
            "txnId=G1&responseCode=U16&Status=FAILURE&message=Declined for security reasons"
        )

        composeTestRule.setContent {
            CashFlowTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                    UpiPaymentFlow(
                        payRequest = UpiPayRequest(
                            amount = 100.0,
                            purpose = "Tea",
                            vpa = "friend@okhdfcbank",
                            targetPackage = "com.google.android.apps.nbu.paisa.user"
                        ),
                        currencySymbol = "₹",
                        onSaveConfirmed = { savedCount++ },
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("upi_result_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Declined for Security").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_upi_open_direct").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_upi_save").assertDoesNotExist()
        assertEquals(0, savedCount)
    }

    @Test
    fun testUpiFlowPendingDoesNotRecordConfirmedExpense() {
        var savedCount = 0
        val owner = fakeRegistryOwner(
            Activity.RESULT_OK,
            "txnId=P1&Status=SUBMITTED&txnRef=PENDING99"
        )

        composeTestRule.setContent {
            CashFlowTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                    UpiPaymentFlow(
                        payRequest = UpiPayRequest(
                            amount = 250.0,
                            purpose = "Snacks",
                            vpa = "store@ybl",
                            targetPackage = "com.phonepe.app"
                        ),
                        currencySymbol = "₹",
                        onSaveConfirmed = { savedCount++ },
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Payment Pending").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_upi_pending_ack").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_upi_save").assertDoesNotExist()
        assertEquals(0, savedCount)
    }

    @Test
    fun testUpiFlowCancelledHidesSaveAction() {
        var savedCount = 0
        val owner = fakeRegistryOwner(Activity.RESULT_CANCELED, "")

        composeTestRule.setContent {
            CashFlowTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                    UpiPaymentFlow(
                        payRequest = UpiPayRequest(
                            amount = 75.0,
                            purpose = "Bus",
                            vpa = "user@paytm",
                            targetPackage = "net.one97.paytm"
                        ),
                        currencySymbol = "₹",
                        onSaveConfirmed = { savedCount++ },
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Payment Cancelled").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_upi_save").assertDoesNotExist()
        assertEquals(0, savedCount)
    }

    @Test
    fun testUpiFlowSuccessSavesVerifiedTransactionAndUtrOnce() {
        var savedCount = 0
        var recordedUtr: String? = null
        val owner = fakeRegistryOwner(
            Activity.RESULT_OK,
            "txnId=G99&responseCode=00&Status=SUCCESS&ApprovalRefNo=432109876543"
        )

        composeTestRule.setContent {
            CashFlowTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                    UpiPaymentFlow(
                        payRequest = UpiPayRequest(
                            amount = 340.0,
                            purpose = "Dinner",
                            vpa = "cafe@okaxis",
                            targetPackage = "com.google.android.apps.nbu.paisa.user"
                        ),
                        currencySymbol = "₹",
                        onSaveConfirmed = { utr ->
                            savedCount++
                            recordedUtr = utr
                        },
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Payment Successful").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ref / UTR: 432109876543").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_upi_save").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, savedCount)
        assertEquals("432109876543", recordedUtr)
    }

    @Suppress("DEPRECATION")
    private fun installFakeUpiAppForUiTest(packageName: String, appLabel: String) {
        val context = org.robolectric.RuntimeEnvironment.getApplication()
        val shadowPm = org.robolectric.Shadows.shadowOf(context.packageManager)
        val pkgInfo = android.content.pm.PackageInfo().apply {
            this.packageName = packageName
            this.applicationInfo = android.content.pm.ApplicationInfo().apply {
                this.packageName = packageName
                this.nonLocalizedLabel = appLabel
            }
        }
        shadowPm.installPackage(pkgInfo)
        val activityInfo = android.content.pm.ActivityInfo().apply {
            this.packageName = packageName
            this.name = "$packageName.PayActivity"
            this.applicationInfo = pkgInfo.applicationInfo
        }
        val component = android.content.ComponentName(packageName, activityInfo.name)
        shadowPm.addOrUpdateActivity(activityInfo)
        val filter = android.content.IntentFilter(Intent.ACTION_VIEW).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            addCategory(Intent.CATEGORY_BROWSABLE)
            addDataScheme("upi")
            addDataAuthority("pay", null)
        }
        shadowPm.addIntentFilterForActivity(component, filter)
        val mainIntent = android.content.IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        shadowPm.addIntentFilterForActivity(component, mainIntent)
    }

    @Test
    fun testUpiPaySheetDirectRedirectWorksWithAmountOnlyAndShowsAppChooser() {
        installFakeUpiAppForUiTest(com.zenith.app.data.upi.UpiService.GOOGLE_PAY_PACKAGE, "Google Pay")
        installFakeUpiAppForUiTest(com.zenith.app.data.upi.UpiService.PHONEPE_PACKAGE, "PhonePe")

        composeTestRule.setContent {
            CashFlowTheme {
                UPIPaySheet(
                    currencySymbol = "₹",
                    onDismiss = {},
                    onSaveTransaction = { _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.onNodeWithTag("upi_amount_field").performTextInput("150")
        composeTestRule.onNodeWithTag("btn_open_upi_app_direct").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("upi_app_picker_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Choose UPI App").assertIsDisplayed()
        composeTestRule.onNodeWithText("Google Pay").assertIsDisplayed()
        composeTestRule.onNodeWithText("PhonePe").assertIsDisplayed()
    }

    @Test
    fun testDirectUpiAppRedirectReturnNotesPaymentAndAttachesNotificationUtr() {
        installFakeUpiAppForUiTest(com.zenith.app.data.upi.UpiService.GOOGLE_PAY_PACKAGE, "Google Pay")
        val lifecycleOwner = object : androidx.lifecycle.LifecycleOwner {
            val registry = androidx.lifecycle.LifecycleRegistry(this)
            override val lifecycle: androidx.lifecycle.Lifecycle get() = registry
        }
        composeTestRule.runOnUiThread {
            lifecycleOwner.registry.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        }
        var savedCount = 0
        var savedUtr: String? = null

        composeTestRule.setContent {
            CashFlowTheme {
                CompositionLocalProvider(
                    androidx.lifecycle.compose.LocalLifecycleOwner provides lifecycleOwner
                ) {
                    UpiPaymentFlow(
                        payRequest = UpiPayRequest(
                            amount = 150.0,
                            purpose = "Tea & Snacks",
                            vpa = "9876543210",
                            targetPackage = com.zenith.app.data.upi.UpiService.GOOGLE_PAY_PACKAGE,
                            launchDirectly = true
                        ),
                        currencySymbol = "₹",
                        onSaveConfirmed = { utr ->
                            savedCount++
                            savedUtr = utr
                        },
                        onDismiss = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Simulate user paying inside Google Pay and Notification Listener detecting the debit
        composeTestRule.runOnUiThread {
            lifecycleOwner.registry.currentState = androidx.lifecycle.Lifecycle.State.STARTED
        }
        com.zenith.app.data.upi.UpiPaymentBus.post(
            com.zenith.app.data.upi.ExtractedUpiPayment(
                amount = 150.0,
                payeeName = "Tea Stall",
                upiTransactionId = "412399887766",
                sourceApp = "Google Pay",
                isDebit = true
            )
        )
        // User switches back to Zenith -> ON_RESUME triggers note confirmation
        composeTestRule.runOnUiThread {
            lifecycleOwner.registry.currentState = androidx.lifecycle.Lifecycle.State.RESUMED
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("upi_result_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Payment Detected").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ref / UTR: 412399887766").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_upi_save").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, savedCount)
        assertEquals("412399887766", savedUtr)
        com.zenith.app.data.upi.UpiPaymentBus.clearPending()
    }

    @Test
    fun testScannedItemsTrackerAndDatePickerAndBrandSplash() {
        var addedBarcode = ""
        var addedProduct = ""
        val tracked = listOf(
            com.zenith.app.data.models.ScannedItemEntity(
                id = 1L,
                barcodeValue = "8901058000123",
                productName = "Filter Coffee",
                addedDateMillis = 1_700_000_000_000L
            )
        )
        val history = listOf(
            com.zenith.app.data.models.TransactionEntity(
                id = 10L,
                title = "Filter Coffee",
                amount = 220.0,
                type = com.zenith.app.data.models.TransactionType.EXPENSE,
                category = "Shopping",
                dateMillis = 1_700_000_000_000L
            ),
            com.zenith.app.data.models.TransactionEntity(
                id = 11L,
                title = "Filter Coffee",
                amount = 280.0,
                type = com.zenith.app.data.models.TransactionType.EXPENSE,
                category = "Shopping",
                dateMillis = 1_700_100_000_000L
            )
        )

        composeTestRule.setContent {
            CashFlowTheme {
                com.zenith.app.ui.components.ScannedItemsTrackerSheet(
                    scannedItems = tracked,
                    allTransactions = history,
                    currencySymbol = "₹",
                    preselectedBarcode = "890999",
                    onAddScannedItem = { code, name ->
                        addedBarcode = code
                        addedProduct = name
                    },
                    onDeleteScannedItem = {},
                    onLogQuickExpense = { _, _, _ -> },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("scanned_barcode_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithText("Filter Coffee").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Last: ₹280 • Best: ₹220 (2x)").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("input_product_name").performScrollTo().performTextInput("Green Tea")
        composeTestRule.onNodeWithTag("btn_save_scanned_item").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals("890999", addedBarcode)
        assertEquals("Green Tea", addedProduct)
    }

    @Test
    fun testAddTransactionDialogDefaultMethodDatePickerAndRedesignedSplash() {
        var capturedMethod = ""
        composeTestRule.setContent {
            CashFlowTheme {
                com.zenith.app.ui.components.AddTransactionDialog(
                    categories = emptyList(),
                    currencySymbol = "₹",
                    defaultPaymentMethod = "Cash",
                    onDismiss = {},
                    onAdd = { _, _, _, _, _, _, method -> capturedMethod = method }
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_pick_tx_date").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_pick_tx_time").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Cash").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
    fun testRedesignedSplashScreenActions() {
        var registerClicks = 0
        var loginClicks = 0
        var guestClicks = 0
        var googleClicks = 0

        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CashFlowTheme(motionSpec = com.zenith.app.ui.theme.ZenithMotionSpec.REDUCED) {
                SplashScreen(
                    onNavigateToLogin = { loginClicks++ },
                    onNavigateToRegister = { registerClicks++ },
                    onContinueAsGuest = { guestClicks++ },
                    onGoogleSignIn = { googleClicks++ },
                    initialShowGetStarted = false
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        // Step 1: 4-slide illustrated tour
        composeTestRule.onNodeWithTag("zenith_splash_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Track Every Rupee Clearly").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_btn_next").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Scan Bills & UPI Automatically").assertIsDisplayed()

        // Skip straight to Step 2: Dedicated Get Started screen
        composeTestRule.onNodeWithTag("splash_btn_skip").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Welcome to Zenith").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_btn_get_started").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("splash_btn_google").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("splash_btn_sign_in").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("splash_btn_guest").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(200)
        composeTestRule.waitForIdle()

        assertEquals(1, registerClicks)
        assertEquals(1, googleClicks)
        assertEquals(1, loginClicks)
        assertEquals(1, guestClicks)

        // Replay tour via View Tour button
        composeTestRule.onNodeWithTag("splash_btn_view_tour").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(400)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("splash_btn_skip").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
    fun testRedesignedSplashScreenLightMode() {
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            CashFlowTheme(
                isDarkMode = false,
                motionSpec = com.zenith.app.ui.theme.ZenithMotionSpec.REDUCED
            ) {
                SplashScreen(
                    onNavigateToLogin = {},
                    onNavigateToRegister = {},
                    onContinueAsGuest = {},
                    onGoogleSignIn = {},
                    initialShowGetStarted = true
                )
            }
        }
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("zenith_splash_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Welcome to Zenith").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_btn_get_started").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_btn_google").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_btn_sign_in").assertIsDisplayed()
        composeTestRule.onNodeWithTag("splash_btn_guest").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [34], qualifiers = "w411dp-h915dp-xxhdpi")
    fun testHomeUpdateAvailablePopupActions() {
        var updateClicks = 0
        var laterTag = ""
        var skipTag = ""
        var changelogClicks = 0
        val release = com.zenith.app.data.update.AppReleaseEntry(
            tagName = "v2.7.0",
            title = "Faster Sync & Insights",
            publishedDate = "2026-12-28",
            summaryBullets = listOf(
                "Faster startup and smoother scrolling",
                "Improved multilingual voice recognition"
            ),
            rawBody = "",
            apkDownloadUrl = "https://github.com/roshzxn/zenith-app/releases/download/v2.7.0/zenith-v2.7.0-release.apk",
            apkSizeBytes = 74L * 1024L * 1024L
        )
        val state = com.zenith.app.data.update.AppUpdateUiState(
            currentVersion = "2.6.0",
            currentBuildCode = 9,
            latestRelease = release,
            isUpdateAvailable = true,
            showHomePopup = true
        )

        composeTestRule.setContent {
            CashFlowTheme(motionSpec = com.zenith.app.ui.theme.ZenithMotionSpec.REDUCED) {
                com.zenith.app.ui.components.UpdateAvailablePopup(
                    state = state,
                    release = release,
                    onUpdateNow = { updateClicks++ },
                    onInstallDownloaded = {},
                    onGrantInstallPermission = {},
                    onLater = { laterTag = it },
                    onSkipVersion = { skipTag = it },
                    onOpenFullChangelog = { changelogClicks++ },
                    onDismiss = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("home_update_popup").assertIsDisplayed()
        composeTestRule.onNodeWithText("Update Available").assertIsDisplayed()
        composeTestRule.onNodeWithText("v2.6.0 → v2.7.0").assertIsDisplayed()
        composeTestRule.onNodeWithText("Faster Sync & Insights").assertIsDisplayed()
        composeTestRule.onNodeWithTag("update_popup_btn_now").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("update_popup_btn_later").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("update_popup_btn_skip").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("update_popup_btn_changelog").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, updateClicks)
        assertEquals("v2.7.0", laterTag)
        assertEquals("v2.7.0", skipTag)
        assertEquals(1, changelogClicks)
    }
}
