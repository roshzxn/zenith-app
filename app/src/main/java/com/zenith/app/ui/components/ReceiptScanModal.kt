package com.zenith.app.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Base64
import android.widget.Toast
import java.io.ByteArrayOutputStream
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.automirrored.outlined.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.zenith.app.data.ai.ParsedReceipt
import com.zenith.app.data.models.ReceiptItemEntity
import com.zenith.app.ui.theme.*
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReceiptScanModal(
    isProcessing: Boolean,
    parsedReceipt: ParsedReceipt?,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onProcessReceipt: (String) -> Unit,
    onProcessReceiptImage: ((imageBase64: String, ocrFallbackText: String) -> Unit)? = null,
    onConfirmSave: () -> Unit,
    onSaveReceiptDetails: ((
        merchant: String,
        amount: Double,
        category: String,
        paymentMethod: String,
        dateStr: String,
        timeStr: String?,
        receiptNumber: String?,
        subtotal: Double,
        discount: Double,
        tax: Double,
        items: List<ReceiptItemEntity>,
        imageUri: String?,
        rawText: String?
    ) -> Unit)? = null,
    onBarcodeScanned: (String) -> Unit,
    defaultPaymentMethod: String = "UPI",
    onOpenManualAdd: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isOcrRunning by remember { mutableStateOf(false) }
    var ocrFailed by remember { mutableStateOf(false) }
    var extractedRawText by remember { mutableStateOf<String?>(null) }
    var detectedBarcodeValue by remember { mutableStateOf<String?>(null) }
    var isCameraPermissionDenied by remember { mutableStateOf(false) }

    // Editable review state after OCR
    var editMerchant by remember { mutableStateOf("") }
    var editReceiptNumber by remember { mutableStateOf("") }
    var editDate by remember { mutableStateOf("Today") }
    var editTime by remember { mutableStateOf("") }
    var editCategory by remember { mutableStateOf("Shopping") }
    var editPaymentMethod by remember(defaultPaymentMethod) { mutableStateOf(defaultPaymentMethod.ifBlank { "UPI" }) }
    var editSubtotal by remember { mutableStateOf("") }
    var editDiscount by remember { mutableStateOf("") }
    var editTax by remember { mutableStateOf("") }
    var editTotal by remember { mutableStateOf("") }

    // Editable Items List
    var receiptItems by remember { mutableStateOf<List<ReceiptItemEntity>>(emptyList()) }

    // Add Item Dialog State
    var showAddItemDialog by remember { mutableStateOf(false) }
    var newItemName by remember { mutableStateOf("") }
    var newItemQty by remember { mutableStateOf("1") }
    var newItemUnitPrice by remember { mutableStateOf("") }
    var showPhotoZoom by remember { mutableStateOf(false) }
    var manualPhotoMode by remember { mutableStateOf(false) }

    // Validation Alert State
    var showMismatchWarning by remember { mutableStateOf(false) }

    val categories = listOf("Food & Dining", "Shopping", "Transportation", "Bills & Utilities", "Healthcare", "Entertainment", "Housing & Rent", "Subscriptions", "Education", "Other")
    val paymentMethods = listOf("UPI", "Cash", "Card", "Bank Transfer", "Other")

    // Update review fields when parsed receipt is ready
    LaunchedEffect(parsedReceipt) {
        if (parsedReceipt != null) {
            editMerchant = parsedReceipt.merchantName
            editReceiptNumber = parsedReceipt.receiptNumber ?: ""
            editDate = parsedReceipt.dateString.ifBlank { "Today" }
            editTime = parsedReceipt.timeString
            editCategory = parsedReceipt.category
            editPaymentMethod = parsedReceipt.paymentMethod
            editSubtotal = if (parsedReceipt.subtotal > 0) String.format(Locale.US, "%.2f", parsedReceipt.subtotal) else ""
            editDiscount = if (parsedReceipt.discount > 0) String.format(Locale.US, "%.2f", parsedReceipt.discount) else ""
            editTax = if (parsedReceipt.tax > 0) String.format(Locale.US, "%.2f", parsedReceipt.tax) else ""
            editTotal = if (parsedReceipt.totalAmount > 0) String.format(Locale.US, "%.2f", parsedReceipt.totalAmount) else ""

            receiptItems = parsedReceipt.items.map {
                ReceiptItemEntity(
                    transactionId = 0,
                    name = it.name,
                    quantity = it.quantity,
                    unitPrice = it.unitPrice,
                    totalPrice = it.totalPrice
                )
            }
            manualPhotoMode = false
            ocrFailed = false
            showMismatchWarning = false
        }
    }

    suspend fun encodeBitmapForVision(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
        runCatching {
            val maxEdge = 1600
            val w = bitmap.width
            val h = bitmap.height
            val scale = minOf(1f, maxEdge.toFloat() / maxOf(w, h).coerceAtLeast(1))
            val scaled = if (scale < 0.99f) {
                Bitmap.createScaledBitmap(bitmap, (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    fun dispatchExtractedBill(bitmap: Bitmap?, ocrText: String) {
        if (onProcessReceiptImage != null && bitmap != null) {
            coroutineScope.launch {
                val b64 = encodeBitmapForVision(bitmap)
                if (!b64.isNullOrBlank()) {
                    onProcessReceiptImage(b64, ocrText)
                } else if (ocrText.isNotBlank()) {
                    onProcessReceipt(ocrText)
                } else {
                    ocrFailed = true
                }
                isOcrRunning = false
            }
        } else if (ocrText.isNotBlank()) {
            onProcessReceipt(ocrText)
            isOcrRunning = false
        } else {
            ocrFailed = true
            isOcrRunning = false
        }
    }

    fun getReceiptsDir(): File {
        return File(context.filesDir, "receipts").apply {
            if (!exists()) mkdirs()
        }
    }

    // Generate a permanent file + FileProvider URI under filesDir/receipts so saved receipt photos survive cache evictions
    fun createPersistentReceiptUri(): Uri? {
        return try {
            val imageFile = File(
                getReceiptsDir(),
                "zenith_receipt_${System.currentTimeMillis()}.jpg"
            )
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                imageFile
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // Copy gallery or temporary image streams into permanent filesDir/receipts storage
    suspend fun persistImageUriLocally(sourceUri: Uri): Uri = withContext(Dispatchers.IO) {
        try {
            val expectedAuthority = "${context.packageName}.fileprovider"
            if (sourceUri.authority == expectedAuthority && sourceUri.path?.contains("receipts/") == true) {
                return@withContext sourceUri
            }
            val destFile = File(getReceiptsDir(), "zenith_receipt_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            }
            if (destFile.exists() && destFile.length() > 0L) {
                FileProvider.getUriForFile(context, expectedAuthority, destFile)
            } else {
                sourceUri
            }
        } catch (e: Exception) {
            e.printStackTrace()
            sourceUri
        }
    }

    suspend fun persistBitmapLocally(bitmap: Bitmap): Uri? = withContext(Dispatchers.IO) {
        try {
            val destFile = File(getReceiptsDir(), "zenith_receipt_${System.currentTimeMillis()}.jpg")
            FileOutputStream(destFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", destFile)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // Process image with ML Kit Text Recognition
    fun processImageForOcr(uri: Uri) {
        coroutineScope.launch {
            isOcrRunning = true
            ocrFailed = false
            try {
                val persistedUri = persistImageUriLocally(uri)
                val image = withContext(Dispatchers.IO) {
                    InputImage.fromFilePath(context, persistedUri)
                }
                selectedImageUri = persistedUri

                val decodedBitmap = withContext(Dispatchers.IO) {
                    runCatching {
                        if (Build.VERSION.SDK_INT >= 28) {
                            val source = ImageDecoder.createSource(context.contentResolver, persistedUri)
                            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                                decoder.isMutableRequired = true
                            }
                        } else {
                            @Suppress("DEPRECATION")
                            MediaStore.Images.Media.getBitmap(context.contentResolver, persistedUri)
                        }
                    }.getOrNull() ?: runCatching {
                        context.contentResolver.openInputStream(persistedUri)?.use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                }
                selectedBitmap = decodedBitmap

                BarcodeScanning.getClient().process(image)
                    .addOnSuccessListener { barcodes ->
                        val found = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                        if (!found.isNullOrBlank()) {
                            detectedBarcodeValue = found
                        }
                    }

                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        val text = visionText.text.trim()
                        if (text.isNotBlank()) extractedRawText = text
                        dispatchExtractedBill(decodedBitmap, text)
                    }
                    .addOnFailureListener {
                        dispatchExtractedBill(decodedBitmap, "")
                    }
            } catch (e: Exception) {
                e.printStackTrace()
                ocrFailed = true
                isOcrRunning = false
            }
        }
    }

    // High-resolution Camera launcher (TakePicture contract)
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        if (success) {
            tempCameraUri?.let { uri -> processImageForOcr(uri) }
        }
    }

    // Fallback thumbnail camera launcher
    val cameraPreviewFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            selectedBitmap = bitmap
            isOcrRunning = true
            ocrFailed = false
            coroutineScope.launch {
                selectedImageUri = persistBitmapLocally(bitmap)
                val image = InputImage.fromBitmap(bitmap, 0)
                BarcodeScanning.getClient().process(image)
                    .addOnSuccessListener { barcodes ->
                        val found = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }?.rawValue
                        if (!found.isNullOrBlank()) {
                            detectedBarcodeValue = found
                        }
                    }

                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                recognizer.process(image)
                    .addOnSuccessListener { visionText ->
                        val text = visionText.text.trim()
                        if (text.isNotBlank()) extractedRawText = text
                        dispatchExtractedBill(bitmap, text)
                    }
                    .addOnFailureListener {
                        dispatchExtractedBill(bitmap, "")
                    }
            }
        }
    }

    fun launchCameraFlow() {
        isCameraPermissionDenied = false
        val uri = createPersistentReceiptUri()
        if (uri != null) {
            tempCameraUri = uri
            try {
                takePictureLauncher.launch(uri)
            } catch (e: Exception) {
                Toast.makeText(context, "No camera app available.", Toast.LENGTH_SHORT).show()
            }
        } else {
            try {
                cameraPreviewFallbackLauncher.launch(null)
            } catch (e: Exception) {
                Toast.makeText(context, "No camera app available.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            isCameraPermissionDenied = false
            launchCameraFlow()
        } else {
            isCameraPermissionDenied = true
            Toast.makeText(context, "Camera permission is required to scan receipts.", Toast.LENGTH_SHORT).show()
        }
    }

    fun onTakePhotoClick() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            launchCameraFlow()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            processImageForOcr(uri)
        }
    }

    fun onChooseGalleryClick() {
        try {
            galleryLauncher.launch("image/*")
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "No gallery or file picker app available.", Toast.LENGTH_SHORT).show()
        }
    }

    fun handleSaveExecution(force: Boolean = false) {
        val totalVal = editTotal.toDoubleOrNull() ?: 0.0
        val subtotalVal = editSubtotal.toDoubleOrNull() ?: totalVal
        val discountVal = editDiscount.toDoubleOrNull() ?: 0.0
        val taxVal = editTax.toDoubleOrNull() ?: 0.0

        if (totalVal <= 0) {
            Toast.makeText(context, "Please enter a valid total amount", Toast.LENGTH_SHORT).show()
            return
        }

        // Validate items sum against total if items exist
        if (receiptItems.isNotEmpty() && !force) {
            val itemsSum = receiptItems.sumOf { it.totalPrice }
            val calculatedExpected = itemsSum - discountVal + taxVal
            if (Math.abs(calculatedExpected - totalVal) > 0.50 && Math.abs(itemsSum - totalVal) > 0.50) {
                showMismatchWarning = true
                return
            }
        }

        if (onSaveReceiptDetails != null) {
            onSaveReceiptDetails(
                editMerchant.ifBlank { "Receipt Purchase" },
                totalVal,
                editCategory,
                editPaymentMethod,
                editDate,
                editTime.ifBlank { null },
                editReceiptNumber.ifBlank { null },
                subtotalVal,
                discountVal,
                taxVal,
                receiptItems,
                selectedImageUri?.toString() ?: tempCameraUri?.toString(),
                extractedRawText
            )
            onDismiss()
        } else {
            onConfirmSave()
            onDismiss()
        }
    }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val doneActions = KeyboardActions(
        onDone = {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    )

    ZenithFormDialogScaffold(
        onDismissRequest = onDismiss,
        anchorBottom = true,
        modifier = Modifier.testTag("receipt_scan_modal"),
        header = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(ZenithTheme.accentPurple.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                            contentDescription = null,
                            tint = ZenithTheme.accentPurple,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Bill & Receipt Scanner",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZenithTheme.textPrimary
                        )
                        Text(
                            text = "All bill types • 1 entry with full item details",
                            fontSize = 11.sp,
                            color = ZenithTheme.textSecondary
                        )
                    }
                }

                IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp).testTag("close_receipt_modal")) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = ZenithTheme.textSecondary)
                }
            }
        },
        footer = if (!isOcrRunning && !isProcessing && !ocrFailed && (parsedReceipt != null || manualPhotoMode)) {
            {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            focusManager.clearFocus()
                            keyboardController?.hide()
                            handleSaveExecution(force = false)
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("confirm_receipt_save_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ZenithTheme.solidIndigo,
                            contentColor = ZenithTheme.onAccentFill
                        )
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        val btnText = if (receiptItems.isNotEmpty()) {
                            "Save Bill as 1 Entry (${receiptItems.size} items)"
                        } else {
                            "Save Bill as 1 Entry"
                        }
                        Text(btnText, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }

                    TextButton(
                        onClick = {
                            selectedBitmap = null
                            selectedImageUri = null
                            tempCameraUri = null
                            extractedRawText = null
                            detectedBarcodeValue = null
                            receiptItems = emptyList()
                            manualPhotoMode = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Scan Another Receipt", color = ZenithTheme.textSecondary, fontSize = 12.sp)
                    }
                }
            }
        } else null
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {

                // Detected product barcode quick-tracker CTA
                detectedBarcodeValue?.let { barcodeVal ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ZenithTheme.accentIndigo.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, ZenithTheme.accentIndigo.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Barcode Detected", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentIndigo)
                                Text(barcodeVal, fontSize = 11.sp, color = ZenithTheme.textSecondary, maxLines = 1)
                            }
                            TextButton(onClick = { onBarcodeScanned(barcodeVal) }) {
                                Text("Track Price →", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentIndigo)
                            }
                        }
                    }
                }

                // Camera Permission Warning Banner if Denied
                if (isCameraPermissionDenied) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ZenithTheme.accentAmber.copy(alpha = 0.15f),
                        border = BorderStroke(1.dp, ZenithTheme.accentAmber.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = ZenithTheme.accentAmber, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Camera permission needed. Grant access or select receipt from gallery.",
                                fontSize = 12.sp,
                                color = ZenithTheme.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (isOcrRunning || isProcessing) {
                    // Loading State
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(ZenithTheme.glassCardBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = ZenithTheme.accentPurple, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.height(14.dp))
                            Text("Scanning receipt text...", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
                            Text("Extracting items, quantities, taxes & total", fontSize = 12.sp, color = ZenithTheme.textSecondary, modifier = Modifier.padding(top = 2.dp))
                        }
                    }
                } else if (ocrFailed) {
                    // Failed OCR State
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ZenithTheme.accentRed.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, ZenithTheme.accentRed.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.WarningAmber, contentDescription = null, tint = ZenithTheme.accentRed, modifier = Modifier.size(40.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Couldn't read this receipt.", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary)
                            Text("Ensure receipt is well-lit and not blurry.", fontSize = 12.sp, color = ZenithTheme.textSecondary, modifier = Modifier.padding(top = 2.dp))

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { onTakePhotoClick() },
                                    modifier = Modifier.weight(1f).height(42.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Try Again", fontSize = 12.sp)
                                }

                                OutlinedButton(
                                    onClick = { onChooseGalleryClick() },
                                    modifier = Modifier.weight(1.2f).height(42.dp),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Choose Another", fontSize = 12.sp)
                                }
                            }

                            if (selectedImageUri != null || selectedBitmap != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = {
                                        ocrFailed = false
                                        manualPhotoMode = true
                                        editMerchant = ""
                                        editTotal = ""
                                        editDate = "Today"
                                    },
                                    modifier = Modifier.fillMaxWidth().height(44.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ZenithTheme.solidIndigo,
                                        contentColor = ZenithTheme.onAccentFill
                                    )
                                ) {
                                    Text("Enter Bill Manually (Keep Photo)", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                                }
                            }
                            if (onOpenManualAdd != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenManualAdd()
                                    }
                                ) {
                                    Text("Enter Manually →", color = ZenithTheme.accentIndigo, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else if (parsedReceipt != null || manualPhotoMode) {
                    // --- FULL OCR REVIEW & EDIT CARD ---
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ZenithTheme.glassCardBg,
                        border = BorderStroke(1.dp, ZenithTheme.accentPurple.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            val badgeLabel = when (parsedReceipt?.extractionSource) {
                                "VISION_AI" -> "✓ Vision AI • 1 Entry"
                                "TEXT_AI" -> "✓ AI Extracted • 1 Entry"
                                "OFFLINE_OCR" -> "Offline OCR • Verify"
                                else -> "Photo Attached • 1 Entry"
                            }
                            val badgeColor = when (parsedReceipt?.extractionSource) {
                                "VISION_AI", "TEXT_AI" -> ZenithTheme.accentGreen
                                "OFFLINE_OCR" -> ZenithTheme.accentAmber
                                else -> ZenithTheme.accentCyan
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("REVIEW BILL DETAILS", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentPurple, letterSpacing = 1.sp)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = badgeColor.copy(alpha = 0.16f)
                                ) {
                                    Text(badgeLabel, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeColor, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                            }

                            selectedBitmap?.let { previewBm ->
                                Spacer(modifier = Modifier.height(10.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(132.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .border(1.dp, ZenithTheme.borderColor, RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (selectedImageUri != null) showPhotoZoom = true
                                        }
                                ) {
                                    Image(
                                        bitmap = previewBm.asImageBitmap(),
                                        contentDescription = "Scanned bill preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color.Black.copy(alpha = 0.65f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp)
                                    ) {
                                        Text(
                                            text = "Tap to zoom",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Merchant Name Field
                            OutlinedTextField(
                                value = editMerchant,
                                onValueChange = { editMerchant = it },
                                label = { Text("Merchant / Store Name", fontSize = 12.sp) },
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words,
                                    imeAction = ImeAction.Next
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewOnFocus(remember { BringIntoViewRequester() }),
                                singleLine = true
                            )

                            Spacer(modifier = Modifier.height(8.dp))

                            // Date & Time Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = editDate,
                                    onValueChange = { editDate = it },
                                    label = { Text("Date", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus(remember { BringIntoViewRequester() }),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = editTime,
                                    onValueChange = { editTime = it },
                                    label = { Text("Time (e.g. 14:22)", fontSize = 11.sp) },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus(remember { BringIntoViewRequester() }),
                                    singleLine = true
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Receipt Number (Invoice #)
                            OutlinedTextField(
                                value = editReceiptNumber,
                                onValueChange = { editReceiptNumber = it },
                                label = { Text("Invoice / Receipt # (Optional)", fontSize = 12.sp) },
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = doneActions,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewOnFocus(remember { BringIntoViewRequester() }),
                                singleLine = true
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            // Category Selector Chips
                            Text("Category", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = ZenithTheme.textSecondary)
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(categories) { cat ->
                                    FilterChip(
                                        colors = ZenithTheme.filterChipColors(),
                                        border = ZenithTheme.filterChipBorder(selected = editCategory == cat),
                                        selected = editCategory == cat,
                                        onClick = { editCategory = cat },
                                        label = {
                                            Text(
                                                text = cat,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Payment Method Dropdown
                            PaymentMethodDropdown(
                                selectedMethod = editPaymentMethod,
                                onMethodSelected = { editPaymentMethod = it },
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = ZenithTheme.borderColor)
                            Spacer(modifier = Modifier.height(10.dp))

                            // --- ITEM LIST HEADER ---
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "RECEIPT ITEMS (${receiptItems.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZenithTheme.textSecondary,
                                    letterSpacing = 1.sp
                                )

                                TextButton(
                                    onClick = {
                                        newItemName = ""
                                        newItemQty = "1"
                                        newItemUnitPrice = ""
                                        showAddItemDialog = true
                                    },
                                    contentPadding = PaddingValues(0.dp)
                                ) {
                                    Text("+ Add Item", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentIndigo)
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            // Item Rows
                            receiptItems.forEachIndexed { index, item ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = ZenithTheme.cardVariantSurface,
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ZenithTheme.textPrimary
                                            )
                                            Text(
                                                text = "${if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity} × $currencySymbol${String.format(Locale.US, "%.2f", item.unitPrice)}",
                                                fontSize = 11.sp,
                                                color = ZenithTheme.textSecondary
                                            )
                                        }

                                        Text(
                                            text = "$currencySymbol${String.format(Locale.US, "%.2f", item.totalPrice)}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ZenithTheme.textPrimary
                                        )

                                        Spacer(modifier = Modifier.width(6.dp))

                                        IconButton(
                                            onClick = {
                                                receiptItems = receiptItems.toMutableList().also { it.removeAt(index) }
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = ZenithTheme.accentRed.copy(alpha = 0.75f), modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = ZenithTheme.borderColor)
                            Spacer(modifier = Modifier.height(10.dp))

                            // Breakdown Fields (Subtotal, Tax, Discount, Total)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = editSubtotal,
                                    onValueChange = { editSubtotal = it },
                                    label = { Text("Subtotal", fontSize = 10.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus(remember { BringIntoViewRequester() }),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = editTax,
                                    onValueChange = { editTax = it },
                                    label = { Text("Tax / GST", fontSize = 10.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus(remember { BringIntoViewRequester() }),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = editDiscount,
                                    onValueChange = { editDiscount = it },
                                    label = { Text("Discount", fontSize = 10.sp) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                                    modifier = Modifier
                                        .weight(1f)
                                        .bringIntoViewOnFocus(remember { BringIntoViewRequester() }),
                                    singleLine = true
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Grand Total Amount Field
                            OutlinedTextField(
                                value = editTotal,
                                onValueChange = { editTotal = it },
                                label = { Text("GRAND TOTAL ($currencySymbol)", fontWeight = FontWeight.Bold, fontSize = 12.sp) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                                keyboardActions = doneActions,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ZenithTheme.accentIndigo,
                                    unfocusedBorderColor = ZenithTheme.borderColor
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewOnFocus(remember { BringIntoViewRequester() }),
                                singleLine = true
                            )
                        }
                    }

                    // Total Mismatch Warning Card
                    if (showMismatchWarning) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ZenithTheme.accentAmber.copy(alpha = 0.15f),
                            border = BorderStroke(1.dp, ZenithTheme.accentAmber.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = ZenithTheme.accentAmber, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Receipt Totals Warning",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = ZenithTheme.accentAmber
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Sum of items (${currencySymbol}${String.format(Locale.US, "%.2f", receiptItems.sumOf { it.totalPrice })}) differs from Grand Total ($currencySymbol$editTotal).",
                                    fontSize = 11.sp,
                                    color = ZenithTheme.textSecondary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { showMismatchWarning = false },
                                        modifier = Modifier.weight(1f).height(36.dp)
                                    ) {
                                        Text("Edit Receipt", fontSize = 11.sp)
                                    }
                                    Button(
                                        onClick = { handleSaveExecution(force = true) },
                                        modifier = Modifier.weight(1f).height(36.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ZenithTheme.solidIndigo,
                                            contentColor = ZenithTheme.onAccentFill
                                        )
                                    ) {
                                        Text("Save Anyway", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Empty Initial State
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ZenithTheme.glassCardBg,
                        border = BorderStroke(1.5.dp, ZenithTheme.borderColor),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(ZenithTheme.accentPurple.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = null,
                                    tint = ZenithTheme.accentPurple,
                                    modifier = Modifier.size(28.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Text(
                                text = "No receipt selected",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZenithTheme.textPrimary
                            )

                            Text(
                                text = "Scan Tamil, English, GST, utility, pharmacy or handwritten bills.\nSaved as 1 entry with all item details viewable.",
                                fontSize = 12.sp,
                                color = ZenithTheme.textSecondary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Buttons: [ Take Photo ] and [ Choose From Gallery ]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onTakePhotoClick() },
                            modifier = Modifier.weight(1f).height(46.dp).testTag("btn_take_photo"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ZenithTheme.solidIndigo,
                                contentColor = ZenithTheme.onAccentFill
                            )
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Take Photo", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }

                        OutlinedButton(
                            onClick = { onChooseGalleryClick() },
                            modifier = Modifier.weight(1f).height(46.dp).testTag("btn_choose_gallery"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Gallery", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }

                    if (onOpenManualAdd != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        TextButton(
                            onClick = {
                                onDismiss()
                                onOpenManualAdd()
                            }
                        ) {
                            Text("Or Enter Transaction Manually →", color = ZenithTheme.accentIndigo, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

    // --- ADD ITEM MANUALLY DIALOG ---
    if (showAddItemDialog) {
        val qtyVal = newItemQty.toDoubleOrNull() ?: 1.0
        val unitPriceVal = newItemUnitPrice.toDoubleOrNull() ?: 0.0
        val calculatedTotal = qtyVal * unitPriceVal

        AlertDialog(
            onDismissRequest = { showAddItemDialog = false },
            containerColor = ZenithTheme.cardSurface,
            title = { Text("Add Receipt Item", fontWeight = FontWeight.Bold, color = ZenithTheme.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = newItemName,
                        onValueChange = { newItemName = it },
                        label = { Text("Item Name") },
                        placeholder = { Text("e.g. Organic Milk, Bread") },
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Next
                        ),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newItemQty,
                            onValueChange = { newItemQty = it },
                            label = { Text("Quantity") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )

                        OutlinedTextField(
                            value = newItemUnitPrice,
                            onValueChange = { newItemUnitPrice = it },
                            label = { Text("Unit Price ($currencySymbol)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                            keyboardActions = doneActions,
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = ZenithTheme.cardVariantSurface,
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Calculated Total:", fontSize = 12.sp, color = ZenithTheme.textSecondary)
                            Text("$currencySymbol${String.format(Locale.US, "%.2f", calculatedTotal)}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ZenithTheme.accentGreen)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newItemName.isNotBlank() && calculatedTotal > 0) {
                            val newItem = ReceiptItemEntity(
                                transactionId = 0,
                                name = newItemName.trim(),
                                quantity = qtyVal,
                                unitPrice = unitPriceVal,
                                totalPrice = calculatedTotal
                            )
                            receiptItems = receiptItems + newItem
                            showAddItemDialog = false
                        } else {
                            Toast.makeText(context, "Please enter item name and price", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ZenithTheme.solidIndigo,
                        contentColor = ZenithTheme.onAccentFill
                    )
                ) {
                    Text("Add to Receipt")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddItemDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showPhotoZoom && selectedImageUri != null) {
        ReceiptImageViewerDialog(
            imageUriString = selectedImageUri.toString(),
            onDismiss = { showPhotoZoom = false }
        )
    }
}
