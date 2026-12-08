package com.example.caprichometro.infrastructure.ui.caprice

import com.example.caprichometro.domain.model.Caprice
import com.example.caprichometro.domain.model.CapriceCategory
import com.google.firebase.firestore.FirebaseFirestoreException

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.example.caprichometro.infrastructure.ui.components.AppIcons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.caprichometro.domain.model.CapricePrice
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.caprichometro.R
import com.example.caprichometro.domain.model.UserProfile
import com.example.caprichometro.domain.validation.DifferentOptionsValidator
import com.example.caprichometro.infrastructure.ui.components.UiErrorTranslator
import com.example.caprichometro.infrastructure.ui.components.UserAvatar
import com.example.caprichometro.infrastructure.ui.components.localizedUiMessage
import com.example.caprichometro.domain.validation.MaxLengthValidator
import com.example.caprichometro.domain.validation.MinLengthValidator
import com.example.caprichometro.domain.validation.NotBlankValidator
import com.example.caprichometro.domain.validation.ValidationResult
import com.example.caprichometro.infrastructure.notification.PollNotificationHelper
import com.example.caprichometro.infrastructure.ui.caprice.CapriceAudienceSheet
import com.example.caprichometro.infrastructure.ui.caprice.CapricePhotoSourceSheet
import com.example.caprichometro.infrastructure.ui.caprice.getTempCameraUri
import com.example.caprichometro.infrastructure.util.ImageCompressor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

// Colores del tema
private val DarkBackground = Color(0xFF0F0F0F)
private val DarkSurface = Color(0xFF1C1C1C)
private val LimeGreen = Color(0xFFD4FF00)
private val TextGray = Color(0xFFAAAAAA)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapriceScreen(
    viewModel: CreateCapriceViewModel,
    friends: List<UserProfile> = emptyList(),
    onCapriceCreated: (Caprice) -> Unit = {},
    onNavigateToActivePoll: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val capriceState by viewModel.state.collectAsState()

    val defaultCompraA = stringResource(R.string.create_default_compra_a)
    val defaultCompraB = stringResource(R.string.create_default_compra_b)
    val defaultPlanA = stringResource(R.string.create_default_plan_a)
    val defaultPlanB = stringResource(R.string.create_default_plan_b)
    val defaultRopaA = stringResource(R.string.create_default_ropa_a)
    val defaultRopaB = stringResource(R.string.create_default_ropa_b)
    val defaultTechA = stringResource(R.string.create_default_tecnologia_a)
    val defaultTechB = stringResource(R.string.create_default_tecnologia_b)
    val defaultComidaA = stringResource(R.string.create_default_comida_a)
    val defaultComidaB = stringResource(R.string.create_default_comida_b)
    val defaultViajesA = stringResource(R.string.create_default_viajes_a)
    val defaultViajesB = stringResource(R.string.create_default_viajes_b)
    val defaultOtroA = stringResource(R.string.create_default_otro_a)
    val defaultOtroB = stringResource(R.string.create_default_otro_b)
    val defaultsByCategory = remember(
        defaultCompraA, defaultCompraB, defaultPlanA, defaultPlanB,
        defaultRopaA, defaultRopaB, defaultTechA, defaultTechB,
        defaultComidaA, defaultComidaB, defaultViajesA, defaultViajesB,
        defaultOtroA, defaultOtroB
    ) {
        mapOf(
            CapriceCategory.COMPRA to (defaultCompraA to defaultCompraB),
            CapriceCategory.PLAN to (defaultPlanA to defaultPlanB),
            CapriceCategory.ROPA to (defaultRopaA to defaultRopaB),
            CapriceCategory.TECNOLOGIA to (defaultTechA to defaultTechB),
            CapriceCategory.COMIDA to (defaultComidaA to defaultComidaB),
            CapriceCategory.VIAJES to (defaultViajesA to defaultViajesB),
            CapriceCategory.OTRO to (defaultOtroA to defaultOtroB)
        )
    }

    var selectedCategory by remember { mutableStateOf(CapriceCategory.COMPRA) }
    var questionText by remember { mutableStateOf("") }
    var answer1 by remember { mutableStateOf(defaultCompraA) }
    var answer2 by remember { mutableStateOf(defaultCompraB) }
    var priceText by remember { mutableStateOf("") }
    var selectedImageUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var tempCameraUri by rememberSaveable { mutableStateOf<Uri?>(null) }
    var showPhotoSourceSheet by remember { mutableStateOf(false) }
    var showAudienceSheet by remember { mutableStateOf(false) }
    var selectAllFriends by remember { mutableStateOf(true) }
    var customSelectedFriendIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var isSubmitting by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        viewModel.onLocationPermissionChanged(hasPerm)
    }

    DisposableEffect(context) {
        val lifecycleOwner = context as? androidx.lifecycle.LifecycleOwner
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                val hasPerm = ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.ACCESS_COARSE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
                viewModel.onLocationPermissionChanged(hasPerm)
                if (!hasPerm && viewModel.state.value.isNearbyDiscoveryEnabled) {
                    viewModel.onNearbyCreationPermissionDenied()
                }
            }
        }
        lifecycleOwner?.lifecycle?.addObserver(observer)
        onDispose {
            lifecycleOwner?.lifecycle?.removeObserver(observer)
            viewModel.resetNearbyCreationState()
        }
    }

    LaunchedEffect(friends) {
        val validIds = friends.map { it.uid }.toSet()
        customSelectedFriendIds = customSelectedFriendIds.intersect(validIds)
    }

    val effectiveSelectedFriendIds = remember(selectAllFriends, customSelectedFriendIds, friends) {
        if (selectAllFriends) {
            friends.map { it.uid }.toSet()
        } else {
            customSelectedFriendIds
        }
    }

    // Launcher de la galería nativa (PickVisualMedia)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        // Si el usuario selecciona foto, la asignamos; si cancela, se conserva la anterior
        if (uri != null) {
            selectedImageUri = uri
        }
    }

    // Launcher de captura directa con la cámara nativa (TakePicture)
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        // Si el disparo fue correcto, fijamos la URI capturada; si canceló, se conserva la previa
        if (success && tempCameraUri != null) {
            selectedImageUri = tempCameraUri
        }
    }

    // Solicitud de permiso de cámara en tiempo de ejecución
    val resources = LocalResources.current
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            try {
                val uri = getTempCameraUri(context)
                tempCameraUri = uri
                cameraLauncher.launch(uri)
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    resources.getString(R.string.camera_error_start, e.message.orEmpty()),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            Toast.makeText(
                context,
                resources.getString(R.string.camera_permission_needed),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val launchCamera = {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            try {
                val uri = getTempCameraUri(context)
                tempCameraUri = uri
                cameraLauncher.launch(uri)
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    resources.getString(R.string.camera_error_start, e.message.orEmpty()),
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            cameraPermissionLauncher.launch(android.Manifest.permission.CAMERA)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.onLocationPermissionChanged(isGranted)
        if (isGranted) {
            viewModel.setNearbyDiscoveryEnabled(true)
        } else {
            viewModel.onNearbyCreationPermissionDenied()
        }
    }

    val toggleNearbyDiscovery: (Boolean) -> Unit = { enabled ->
        if (!enabled) {
            viewModel.setNearbyDiscoveryEnabled(false)
        } else {
            val hasCoarsePermission = ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
            if (hasCoarsePermission) {
                viewModel.setNearbyDiscoveryEnabled(true)
            } else {
                locationPermissionLauncher.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
            }
        }
    }

    val questionValidatorChain = remember {
        val notBlank = NotBlankValidator("La pregunta")
        notBlank
            .setNext(MinLengthValidator("La pregunta", minLength = 6))
            .setNext(MaxLengthValidator("La pregunta", maxLength = 200))
        notBlank
    }

    val optionsValidator = remember { DifferentOptionsValidator() }
    val optionLengthValidator = remember { MaxLengthValidator("Cada opción", maxLength = 60) }

    val parsedPriceResult = remember(priceText) { CapricePrice.parseOptional(priceText) }
    val isPriceValid = parsedPriceResult.isSuccess
    val priceErrorText = stringResource(R.string.create_price_invalid_error)
    val saveErrorTitleText = stringResource(R.string.create_save_error_title)
    val isFormFilled = questionText.isNotBlank() && answer1.isNotBlank() && answer2.isNotBlank() && isPriceValid
    var saveErrorMessage by remember { mutableStateOf<String?>(null) }

    val submitCaprice: () -> Unit = submit@{
        if (isSubmitting) return@submit
        val questionResult = questionValidatorChain.validate(questionText)
        if (questionResult is ValidationResult.Error) {
            Toast.makeText(
                context,
                UiErrorTranslator.translate(questionResult.message, resources),
                Toast.LENGTH_SHORT
            ).show()
        } else {
            val opt1LengthResult = optionLengthValidator.validate(answer1)
            val opt2LengthResult = optionLengthValidator.validate(answer2)
            val optionsLengthError = (opt1LengthResult as? ValidationResult.Error)
                ?: (opt2LengthResult as? ValidationResult.Error)
            val optionsResult = optionsLengthError ?: optionsValidator.validate(Pair(answer1, answer2))
            if (optionsResult is ValidationResult.Error) {
                Toast.makeText(
                    context,
                    UiErrorTranslator.translate(optionsResult.message, resources),
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                val parsedPrice = parsedPriceResult.getOrNull()
                if (parsedPriceResult.isFailure) {
                    Toast.makeText(context, priceErrorText, Toast.LENGTH_SHORT).show()
                } else {
                    val typeString = selectedCategory.firestoreValue
                    saveErrorMessage = null
                    isSubmitting = true
                    coroutineScope.launch {
                        val trimmedQuestion = questionText.trim()
                        var photoProcessError: String? = null
                        val imageBytes = selectedImageUri?.let { uri ->
                            try {
                                ImageCompressor.compressUriToWebP(context, uri)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                photoProcessError = e.message
                                null
                            }
                        }

                        if (selectedImageUri != null && imageBytes == null) {
                            isSubmitting = false
                            val readableError = photoProcessError
                                ?.takeIf { it.isNotBlank() }
                                ?.let { UiErrorTranslator.translate(it, resources) }
                                ?: resources.getString(R.string.create_photo_process_error)
                            Toast.makeText(
                                context,
                                readableError,
                                Toast.LENGTH_SHORT
                            ).show()
                            return@launch
                        }

                        val saveResult = viewModel.saveCaprice(
                            type = typeString,
                            questionText = trimmedQuestion,
                            answer1 = answer1.trim(),
                            answer2 = answer2.trim(),
                            imageBytes = imageBytes,
                            visibleToUserIds = if (selectAllFriends) null else effectiveSelectedFriendIds.toList(),
                            nearbyCell = if (capriceState.isNearbyDiscoveryEnabled) capriceState.preparedNearbyCell else null,
                            locationCell = capriceState.preparedLocationCell ?: capriceState.preparedNearbyCell,
                            price = parsedPrice
                        )

                        isSubmitting = false
                        if (saveResult.isSuccess) {
                            val createdCaprice = saveResult.getOrNull()
                            createdCaprice?.let(onCapriceCreated)
                            selectedCategory = CapriceCategory.COMPRA
                            selectAllFriends = true
                            customSelectedFriendIds = emptySet()
                            questionText = ""
                            answer1 = defaultCompraA
                            answer2 = defaultCompraB
                            priceText = ""
                            selectedImageUri = null
                            saveErrorMessage = null
                            PollNotificationHelper.showCapriceCreatedNotification(
                                context = context,
                                capriceQuestion = createdCaprice?.question ?: trimmedQuestion,
                                capriceId = createdCaprice?.id.orEmpty(),
                                recipientUserId = createdCaprice?.userId.orEmpty()
                            )
                            onNavigateToActivePoll()
                        } else {
                            val saveError = saveResult.exceptionOrNull()
                            saveErrorMessage = if (saveError is FirebaseFirestoreException &&
                                saveError.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                            ) {
                                resources.getString(R.string.create_save_denied_check_clock)
                            } else {
                                saveError?.message ?: saveErrorTitleText
                            }
                        }
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = DarkBackground,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.create_screen_title),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { heading() },
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                saveErrorMessage?.let { errorText ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2B181A)),
                        border = BorderStroke(1.dp, Color(0xFFFF6B6B).copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                            .semantics { liveRegion = LiveRegionMode.Assertive }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.create_save_error_title),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = localizedUiMessage(errorText),
                                    color = Color(0xFFFFB4B4),
                                    fontSize = 11.sp
                                )
                            }
                            TextButton(
                                onClick = submitCaprice,
                                enabled = !isSubmitting,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.action_retry),
                                    color = LimeGreen,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Button(
                    onClick = submitCaprice,
                    enabled = isFormFilled &&
                        !isSubmitting &&
                        !capriceState.isPreparingNearbyLocation &&
                        (!capriceState.isNearbyDiscoveryEnabled || !capriceState.preparedNearbyCell.isNullOrBlank()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                        .height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = LimeGreen,
                    contentColor = Color.Black,
                    disabledContainerColor = Color(0xFF2C2C2E),
                    disabledContentColor = Color(0xFF9E9EA4)
                )
            ) {
                val loadingCd = stringResource(R.string.action_loading)
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(24.dp)
                            .semantics { contentDescription = loadingCd },
                        color = Color.White,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = when {
                                capriceState.isNearbyDiscoveryEnabled && !capriceState.preparedNearbyCell.isNullOrBlank() ->
                                    stringResource(R.string.create_submit_general)
                                (if (selectAllFriends) friends.size else effectiveSelectedFriendIds.size) > 0 -> {
                                    val selectedCount = if (selectAllFriends) friends.size else effectiveSelectedFriendIds.size
                                    pluralStringResource(
                                        R.plurals.create_submit_friends_count,
                                        selectedCount,
                                        selectedCount
                                    )
                                }
                                else -> stringResource(R.string.create_submit_friends)
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                    }
                }
            }
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = stringResource(R.string.create_type_label),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CapriceCategory.entries.forEach { category ->
                    val isSelected = selectedCategory == category
                    val labelRes = when (category) {
                        CapriceCategory.COMPRA -> R.string.create_type_compra_chip
                        CapriceCategory.PLAN -> R.string.create_type_plan_chip
                        CapriceCategory.ROPA -> R.string.type_ropa
                        CapriceCategory.TECNOLOGIA -> R.string.type_tecnologia
                        CapriceCategory.COMIDA -> R.string.type_comida
                        CapriceCategory.VIAJES -> R.string.type_viajes
                        CapriceCategory.OTRO -> R.string.type_otro
                    }
                    Button(
                        onClick = {
                            val (nextA, nextB) = viewModel.selectCategory(
                                previousCategory = selectedCategory,
                                nextCategory = category,
                                currentAnswer1 = answer1,
                                currentAnswer2 = answer2,
                                defaultsByCategory = defaultsByCategory
                            )
                            selectedCategory = category
                            answer1 = nextA
                            answer2 = nextB
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .semantics {
                                role = Role.RadioButton
                                selected = isSelected
                            },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSelected) LimeGreen else DarkSurface,
                            contentColor = if (isSelected) Color.Black else Color.White
                        )
                    ) {
                        Text(text = stringResource(labelRes), fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.create_question_label),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.create_char_count, questionText.length, 200),
                    color = if (questionText.length > 200) Color(0xFFFF6B6B) else TextGray,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = questionText,
                onValueChange = { questionText = it },
                placeholder = {
                    val questionPlaceholderRes = when (selectedCategory) {
                        CapriceCategory.COMPRA -> R.string.create_question_placeholder
                        CapriceCategory.PLAN -> R.string.create_question_placeholder_plan
                        CapriceCategory.ROPA -> R.string.create_question_placeholder_ropa
                        CapriceCategory.TECNOLOGIA -> R.string.create_question_placeholder_tecnologia
                        CapriceCategory.COMIDA -> R.string.create_question_placeholder_comida
                        CapriceCategory.VIAJES -> R.string.create_question_placeholder_viajes
                        CapriceCategory.OTRO -> R.string.create_question_placeholder_otro
                    }
                    Text(
                        text = stringResource(questionPlaceholderRes),
                        color = TextGray
                    )
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeGreen,
                    unfocusedBorderColor = Color(0xFF65656E),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.create_option_a_label),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.create_char_count, answer1.length, 60),
                    color = if (answer1.length > 60) Color(0xFFFF6B6B) else TextGray,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = answer1,
                onValueChange = { answer1 = it },
                placeholder = {
                    Text(
                        text = defaultsByCategory[selectedCategory]?.first ?: defaultCompraA,
                        color = TextGray
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeGreen,
                    unfocusedBorderColor = Color(0xFF65656E),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.create_option_b_label),
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.create_char_count, answer2.length, 60),
                    color = if (answer2.length > 60) Color(0xFFFF6B6B) else TextGray,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = answer2,
                onValueChange = { answer2 = it },
                placeholder = {
                    Text(
                        text = defaultsByCategory[selectedCategory]?.second ?: defaultCompraB,
                        color = TextGray
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeGreen,
                    unfocusedBorderColor = Color(0xFF65656E),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White
                )
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = stringResource(R.string.create_price_label),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = priceText,
                onValueChange = { priceText = it },
                placeholder = { Text(text = stringResource(R.string.create_price_placeholder), color = TextGray) },
                trailingIcon = {
                    Text(
                        text = "€",
                        color = LimeGreen,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                },
                singleLine = true,
                isError = priceText.isNotBlank() && !isPriceValid,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LimeGreen,
                    unfocusedBorderColor = Color(0xFF65656E),
                    errorBorderColor = Color(0xFFFF5252),
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    errorTextColor = Color.White
                )
            )
            if (priceText.isNotBlank() && !isPriceValid) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.create_price_invalid_error),
                    color = Color(0xFFFF5252),
                    fontSize = 12.sp,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = stringResource(R.string.create_photo_optional_label),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (selectedImageUri != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.5.dp, LimeGreen.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                ) {
                    AsyncImage(
                        model = selectedImageUri,
                        contentDescription = stringResource(R.string.create_photo_selected_cd),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { showPhotoSourceSheet = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.Black.copy(alpha = 0.75f),
                                contentColor = LimeGreen
                            ),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            Text(stringResource(R.string.action_change), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        IconButton(
                            onClick = { selectedImageUri = null },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .background(Color.Black.copy(alpha = 0.75f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.create_photo_remove),
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            } else {
                val addPhotoCd = stringResource(R.string.create_add_photo_desc)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .background(DarkSurface, RoundedCornerShape(12.dp))
                        .border(1.dp, Color(0xFF65656E), RoundedCornerShape(12.dp))
                        .clickable(
                            role = Role.Button,
                            onClickLabel = addPhotoCd
                        ) { showPhotoSourceSheet = true },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = AppIcons.PhotoCamera,
                            contentDescription = null,
                            tint = LimeGreen,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.create_add_photo_prompt),
                            color = TextGray,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = stringResource(R.string.create_audience_section_title),
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 20.sp,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(10.dp))

            val audienceTitle = when {
                selectAllFriends && friends.isEmpty() -> stringResource(R.string.create_audience_no_friends)
                selectAllFriends -> stringResource(R.string.create_audience_all_friends)
                effectiveSelectedFriendIds.isEmpty() -> stringResource(R.string.create_audience_zero_friends)
                else -> pluralStringResource(
                    R.plurals.create_audience_some_friends,
                    friends.size,
                    effectiveSelectedFriendIds.size,
                    friends.size
                )
            }
            val audienceSubtitle = stringResource(
                when {
                    selectAllFriends -> R.string.create_audience_sub_all_friends
                    friends.isEmpty() -> R.string.create_audience_sub_empty
                    effectiveSelectedFriendIds.isEmpty() -> R.string.create_audience_sub_private
                    else -> R.string.create_audience_sub_pick
                }
            )

            val chooseFriendsCd = stringResource(R.string.create_choose_friends_desc)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DarkSurface)
                    .border(1.dp, Color(0xFF65656E), RoundedCornerShape(18.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = chooseFriendsCd
                    ) { showAudienceSheet = true }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.Group, contentDescription = null, tint = LimeGreen, modifier = Modifier.size(32.dp))
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(text = audienceTitle, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Text(text = audienceSubtitle, color = TextGray, fontSize = 14.sp, lineHeight = 20.sp)
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = TextGray,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(DarkSurface)
                    .border(1.dp, Color(0xFF65656E), RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                val generalToggleEnabled = !isSubmitting && !capriceState.isPreparingNearbyLocation
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .toggleable(
                            value = capriceState.isNearbyDiscoveryEnabled,
                            enabled = generalToggleEnabled,
                            role = Role.Switch,
                            onValueChange = toggleNearbyDiscovery
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, tint = LimeGreen, modifier = Modifier.size(32.dp))
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.create_general_title),
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 18.sp
                        )
                        Text(
                            text = stringResource(R.string.create_general_description),
                            color = TextGray,
                            fontSize = 14.sp,
                            lineHeight = 20.sp
                        )
                    }
                    Switch(
                        checked = capriceState.isNearbyDiscoveryEnabled,
                        onCheckedChange = null,
                        enabled = generalToggleEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.Black,
                            checkedTrackColor = LimeGreen,
                            uncheckedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFF2C2C2E)
                        )
                    )
                }

                if (capriceState.isPreparingNearbyLocation) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = LimeGreen,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.create_general_getting_zone),
                            color = LimeGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                } else if (capriceState.isNearbyDiscoveryEnabled && !capriceState.preparedNearbyCell.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.create_general_zone_ready),
                        color = LimeGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }

                capriceState.nearbyCreationError?.let { errorMsg ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = localizedUiMessage(errorMsg),
                        color = Color(0xFFFF6B6B),
                        fontSize = 12.sp,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive }
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = { toggleNearbyDiscovery(true) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(stringResource(R.string.action_retry), color = LimeGreen, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                val settingsIntent = if (capriceState.nearbyCreationNeedsLocationServices) {
                                    Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                                } else {
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.fromParts("package", context.packageName, null)
                                    )
                                }
                                context.startActivity(settingsIntent)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(stringResource(R.string.action_open_app_settings), color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkSurface, RoundedCornerShape(18.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.Schedule, contentDescription = null, tint = LimeGreen, modifier = Modifier.size(32.dp))
                Spacer(modifier = Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.create_duration_title),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = stringResource(R.string.create_duration_subtitle),
                        color = TextGray,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkSurface, RoundedCornerShape(18.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .semantics(mergeDescendants = true) {},
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(AppIcons.Group, contentDescription = null, tint = LimeGreen, modifier = Modifier.size(32.dp))
                Spacer(modifier = Modifier.width(14.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.create_audience_selected_title),
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = audienceSubtitle,
                        color = TextGray,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(30.dp))
        }

        // Modal selector: Cámara nativa vs Galería
        if (showPhotoSourceSheet) {
            CapricePhotoSourceSheet(
                hasSelectedImage = selectedImageUri != null,
                onDismiss = { showPhotoSourceSheet = false },
                onTakePhoto = {
                    showPhotoSourceSheet = false
                    launchCamera()
                },
                onPickGallery = {
                    showPhotoSourceSheet = false
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemovePhoto = {
                    showPhotoSourceSheet = false
                    selectedImageUri = null
                }
            )
        }

        if (showAudienceSheet) {
            CapriceAudienceSheet(
                friends = friends,
                selectAllFriends = selectAllFriends,
                effectiveSelectedFriendIds = effectiveSelectedFriendIds,
                onDismiss = { showAudienceSheet = false },
                onSelectionChange = { newSelectAll, newCustomIds ->
                    selectAllFriends = newSelectAll
                    customSelectedFriendIds = newCustomIds
                }
            )
        }
    }
}
