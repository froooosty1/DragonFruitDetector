package com.example.dragonfruitdetector

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.room.Room
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.tensorflow.lite.Interpreter
import java.io.BufferedReader
import java.io.FileInputStream
import java.io.InputStreamReader
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.Executors

enum class AppScreen {
    DASHBOARD,
    SCANNER,
    RECORDS,
    GUIDE,
    FAQ,
    SETTINGS
}

class MainActivity : ComponentActivity() {

    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private var tfliteInterpreter: Interpreter? = null
    private var labels = listOf<String>()
    private var database: AppDatabase? = null

    private var detections by mutableStateOf<List<DragonFruitDetection>>(emptyList())
    private var imageWidth by mutableIntStateOf(480)
    private var imageHeight by mutableIntStateOf(640)
    private var surfaceProvider by mutableStateOf<Preview.SurfaceProvider?>(null)

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize Database
        try {
            database = Room.databaseBuilder(
                applicationContext,
                AppDatabase::class.java, "dragon-fruit-db"
            ).build()
        } catch (e: Exception) {
            Log.e("DragonFruit", "Database init error", e)
        }

        try {
            tfliteInterpreter = Interpreter(loadModelFile())
            labels = loadLabels()
        } catch (e: Exception) {
            Log.e("DragonFruit", "Error loading model or labels", e)
        }

        setContent {
            var currentScreen by remember { mutableStateOf(AppScreen.DASHBOARD) }
            val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
            val scope = rememberCoroutineScope()

            // Permission handling
            var hasCameraPermission by remember {
                mutableStateOf(
                    ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.CAMERA
                    ) == PackageManager.PERMISSION_GRANTED
                )
            }

            val permissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
                onResult = { isGranted ->
                    hasCameraPermission = isGranted
                    if (isGranted) {
                        currentScreen = AppScreen.SCANNER
                    }
                }
            )

            // Handle back press
            if (currentScreen != AppScreen.DASHBOARD) {
                BackHandler {
                    currentScreen = AppScreen.DASHBOARD
                }
            }

            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    AppDrawer(
                        currentScreen = currentScreen,
                        onScreenSelected = { screen ->
                            if (screen == AppScreen.SCANNER && !hasCameraPermission) {
                                permissionLauncher.launch(Manifest.permission.CAMERA)
                            } else {
                                currentScreen = screen
                            }
                            scope.launch { drawerState.close() }
                        }
                    )
                }
            ) {
                Scaffold(
                    topBar = {
                        CenterAlignedTopAppBar(
                            title = {
                                Text(
                                    "DragonFruit AI",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp
                                )
                            },
                            navigationIcon = {
                                IconButton(onClick = { scope.launch { drawerState.open() } }) {
                                    Icon(Icons.Default.Menu, contentDescription = "Menu")
                                }
                            },
                            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                                containerColor = DarkGreen,
                                titleContentColor = Color.White,
                                navigationIconContentColor = Color.White
                            )
                        )
                    }
                ) { padding ->
                    Box(
                        modifier = Modifier
                            .padding(padding)
                            .fillMaxSize()
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(LightGreenBg, Color.White)
                                )
                            )
                    ) {
                        when (currentScreen) {
                            AppScreen.DASHBOARD -> DashboardScreen(
                                onStartScan = {
                                    if (hasCameraPermission) {
                                        currentScreen = AppScreen.SCANNER
                                    } else {
                                        permissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                onOpenGuide = { currentScreen = AppScreen.GUIDE },
                                onOpenFaq = { currentScreen = AppScreen.FAQ }
                            )
                            AppScreen.SCANNER -> {
                                if (hasCameraPermission) {
                                    RipenessScreen(
                                        detections = detections,
                                        imageWidth = imageWidth,
                                        imageHeight = imageHeight,
                                        onSurfaceProviderReady = { provider ->
                                            surfaceProvider = provider
                                            startCamera(provider)
                                        }
                                    )
                                } else {
                                    currentScreen = AppScreen.DASHBOARD
                                }
                            }
                            AppScreen.RECORDS -> {
                                database?.let { db ->
                                    RecordsScreen(
                                        database = db,
                                        onBack = { currentScreen = AppScreen.DASHBOARD },
                                        onDeleteAll = {
                                            scope.launch(Dispatchers.IO) {
                                                db.fruitDao().deleteAll()
                                            }
                                        }
                                    )
                                }
                            }
                            AppScreen.GUIDE -> GuideScreen(onBack = { currentScreen = AppScreen.DASHBOARD })
                            AppScreen.FAQ -> FaqScreen(onBack = { currentScreen = AppScreen.DASHBOARD })
                            AppScreen.SETTINGS -> SettingsScreen(onBack = { currentScreen = AppScreen.DASHBOARD })
                        }
                    }
                }
            }
        }
    }

    private fun loadModelFile(): MappedByteBuffer {
        val fileDescriptor = assets.openFd("mode.tflite")
        val inputStream = FileInputStream(fileDescriptor.fileDescriptor)
        val fileChannel = inputStream.channel
        val startOffset = fileDescriptor.startOffset
        val declaredLength = fileDescriptor.declaredLength
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength)
    }

    private fun loadLabels(): List<String> {
        val labelsList = mutableListOf<String>()
        try {
            val reader = BufferedReader(InputStreamReader(assets.open("labels.txt")))
            var line: String? = reader.readLine()
            while (line != null) {
                if (line.isNotBlank()) {
                    val cleaned = line.replace(Regex("^[0-9]+ "), "").trim()
                    labelsList.add(cleaned)
                }
                line = reader.readLine()
            }
            reader.close()
        } catch (e: Exception) {
            return listOf("Ripe", "UnRipe")
        }
        return labelsList
    }

    private fun startCamera(sp: Preview.SurfaceProvider) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(sp) }
            val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .setTargetRotation(windowManager.defaultDisplay.rotation)
                .build()
                .also { analysis ->
                    tfliteInterpreter?.let { interpreter ->
                        val analyzer = DragonFruitRipenessAnalyzer(interpreter, labels) { results ->
                            detections = results
                            saveDetectionsToHistory(results)
                        }.apply {
                            onFrameAnalyzed = { _, w, h ->
                                imageWidth = w
                                imageHeight = h
                            }
                        }
                        analysis.setAnalyzer(cameraExecutor, analyzer)
                    }
                }
            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
            try {
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageAnalyzer)
            } catch (exc: Exception) {
                Log.e("DragonFruit", "Binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private var lastSavedTime = 0L
    private fun saveDetectionsToHistory(results: List<DragonFruitDetection>) {
        val currentTime = System.currentTimeMillis()
        if (currentTime - lastSavedTime < 5000) return

        results.firstOrNull { it.score > 0.80f }?.let { best ->
            if (best.label != "Scanning" && !best.label.contains("BACKGROUND")) {
                lastSavedTime = currentTime
                database?.let { db ->
                    CoroutineScope(Dispatchers.IO).launch {
                        db.fruitDao().insert(
                            ScannedFruit(
                                label = best.label,
                                confidence = (best.score * 100).toInt()
                            )
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        cameraExecutor.shutdown()
        tfliteInterpreter?.close()
    }
}

@Composable
fun AppDrawer(currentScreen: AppScreen, onScreenSelected: (AppScreen) -> Unit) {
    ModalDrawerSheet(
        drawerContainerColor = LightGreenBg
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
                .background(DarkGreen),
            contentAlignment = androidx.compose.ui.Alignment.BottomStart
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("DragonFruit AI", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Smarter Farming", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
            }
        }
        Spacer(modifier = Modifier.height(12.dp))
        NavigationDrawerItem(
            icon = { Icon(Icons.Default.Dashboard, contentDescription = null) },
            label = { Text("Dashboard") },
            selected = currentScreen == AppScreen.DASHBOARD,
            onClick = { onScreenSelected(AppScreen.DASHBOARD) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )
        NavigationDrawerItem(
            icon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
            label = { Text("AI Scanner") },
            selected = currentScreen == AppScreen.SCANNER,
            onClick = { onScreenSelected(AppScreen.SCANNER) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )
        NavigationDrawerItem(
            icon = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
            label = { Text("Ripeness Guide") },
            selected = currentScreen == AppScreen.GUIDE,
            onClick = { onScreenSelected(AppScreen.GUIDE) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )
        NavigationDrawerItem(
            icon = { Icon(Icons.AutoMirrored.Filled.Help, contentDescription = null) },
            label = { Text("FAQ") },
            selected = currentScreen == AppScreen.FAQ,
            onClick = { onScreenSelected(AppScreen.FAQ) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )
        NavigationDrawerItem(
            icon = { Icon(Icons.Default.History, contentDescription = null) },
            label = { Text("History") },
            selected = currentScreen == AppScreen.RECORDS,
            onClick = { onScreenSelected(AppScreen.RECORDS) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp, horizontal = 16.dp))
        NavigationDrawerItem(
            icon = { Icon(Icons.Default.Settings, contentDescription = null) },
            label = { Text("Settings") },
            selected = currentScreen == AppScreen.SETTINGS,
            onClick = { onScreenSelected(AppScreen.SETTINGS) },
            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding)
        )
    }
}