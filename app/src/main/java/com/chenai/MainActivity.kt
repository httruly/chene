package com.chenai

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.chenai.data.ParkRecord
import com.chenai.service.BluetoothMonitorService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestPermissions()
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    MainScreen()
                }
            }
        }
    }

    private fun requestPermissions() {
        val perms = mutableListOf(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            perms.add(android.Manifest.permission.BLUETOOTH_CONNECT)
            perms.add(android.Manifest.permission.BLUETOOTH_SCAN)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val toRequest = perms.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }.toTypedArray()
        if (toRequest.isNotEmpty()) {
            requestPermissionLauncher.launch(toRequest)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(viewModel: MainViewModel = viewModel()) {
    val context = LocalContext.current
    val carBtName by viewModel.carBluetoothName.collectAsState()
    val lastRecord by viewModel.lastParkRecord.collectAsState()
    val btConnected by viewModel.btConnected.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val parkHistory by viewModel.parkHistory.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    var showRecordConfirm by remember { mutableStateOf(false) }
    var showNoteEdit by remember { mutableStateOf(false) }
    var noteInput by remember { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        BluetoothMonitorService.start(context)
    }

    if (showHistory) {
        ParkHistoryScreen(parkHistory, context, onBack = { showHistory = false })
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(context.getString(R.string.app_name), fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.primary,
                titleContentColor = MaterialTheme.colorScheme.onPrimary
            )
        )

        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            BluetoothStatusCard(carBtName, btConnected)
            ParkingRecordCard(lastRecord, onEditNote = { note ->
                noteInput = note
                showNoteEdit = true
            })
            ActionButtons(
                isRecording = isRecording,
                onRecord = { showRecordConfirm = true },
                onNavigate = { navigateToMap(context, lastRecord) },
                onHistory = { showHistory = true },
                onSettings = { showSettings = true }
            )
        }
    }

    if (showRecordConfirm) {
        AlertDialog(
            onDismissRequest = { showRecordConfirm = false },
            title = { Text("记录当前位置") },
            text = { Text("确定记录当前位置为停车位置？") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.recordCurrentLocation()
                    showRecordConfirm = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showRecordConfirm = false }) { Text("取消") }
            }
        )
    }

    if (showNoteEdit && lastRecord != null) {
        AlertDialog(
            onDismissRequest = { showNoteEdit = false },
            title = { Text("编辑备注") },
            text = {
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    label = { Text("备注内容") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = false,
                    minLines = 2
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.saveParkNote(noteInput)
                    showNoteEdit = false
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = { showNoteEdit = false }) { Text("取消") }
            }
        )
    }

    if (showSettings) {
        SettingsDialog(viewModel, carBtName, onDismiss = { showSettings = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParkHistoryScreen(history: List<ParkRecord>, context: android.content.Context, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("停车记录", fontWeight = FontWeight.Bold) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.primary,
                titleContentColor = MaterialTheme.colorScheme.onPrimary,
                navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
            )
        )

        if (history.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("暂无记录", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                history.forEachIndexed { i, r ->
                    HistoryCard(index = i + 1, record = r, context = context)
                }
            }
        }
    }
}

@Composable
fun HistoryCard(index: Int, record: ParkRecord, context: android.content.Context) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("#$index", fontWeight = FontWeight.Bold, fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(record.timestamp)),
                    fontSize = 14.sp, fontWeight = FontWeight.Medium
                )
            }
            Spacer(Modifier.height(6.dp))
            Text("纬度：${"%.6f".format(record.latitude)}", fontSize = 13.sp)
            Text("经度：${"%.6f".format(record.longitude)}", fontSize = 13.sp)
            if (record.note.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("备注：", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(record.note, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.height(6.dp))
            }
            Button(
                onClick = { navigateToMap(context, record) },
                modifier = Modifier.fillMaxWidth().height(40.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("导航到这里", fontSize = 14.sp)
            }
        }
    }
}

@Composable
fun BluetoothStatusCard(carBtName: String, connected: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.DirectionsCar, contentDescription = null,
                    modifier = Modifier.size(28.dp), tint = if (connected) Color(0xFF4CAF50) else Color(0xFF9E9E9E))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("车载蓝牙", fontWeight = FontWeight.Medium, fontSize = 16.sp)
                    Text(
                        text = if (carBtName.isBlank()) "未设置" else carBtName,
                        fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("状态：", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = if (connected) "已连接" else "未连接",
                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    color = if (connected) Color(0xFF4CAF50) else Color(0xFF9E9E9E)
                )
            }
        }
    }
}

@Composable
fun ParkingRecordCard(record: ParkRecord?, onEditNote: (String) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, contentDescription = null,
                    modifier = Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("上次停车位置", fontWeight = FontWeight.Medium, fontSize = 16.sp)
            }
            Spacer(Modifier.height(12.dp))
            if (record != null) {
                Text("纬度：${"%.6f".format(record.latitude)}", fontSize = 14.sp)
                Text("经度：${"%.6f".format(record.longitude)}", fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "停车时间：${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(record.timestamp))}",
                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("备注：", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        text = if (record.note.isNotBlank()) record.note else "无",
                        fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        color = if (record.note.isNotBlank()) MaterialTheme.colorScheme.primary else Color(0xFF9E9E9E)
                    )
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { onEditNote(record.note) }, modifier = Modifier.size(20.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "编辑备注",
                            modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                Text("暂无记录", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun ActionButtons(isRecording: Boolean, onRecord: () -> Unit, onNavigate: () -> Unit, onHistory: () -> Unit, onSettings: () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(
            onClick = onNavigate,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("导航", fontSize = 16.sp)
        }
        Button(
            onClick = onRecord,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(12.dp),
            enabled = !isRecording,
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF9800))
        ) {
            if (isRecording) {
                CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            } else {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(if (isRecording) "定位中..." else "记录当前位置", fontSize = 16.sp)
        }
        OutlinedButton(
            onClick = onHistory,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("停车记录", fontSize = 16.sp)
        }
        OutlinedButton(
            onClick = onSettings,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("设置", fontSize = 16.sp)
        }
    }
}

@Composable
fun SettingsDialog(viewModel: MainViewModel, currentName: String, onDismiss: () -> Unit) {
    val connectedDevices by viewModel.currentlyConnectedDevices.collectAsState()
    var btNameInput by remember { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("车载蓝牙设置", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (connectedDevices.isNotEmpty()) {
                    connectedDevices.forEach { name ->
                        val isActive = name == btNameInput
                        Button(
                            onClick = {
                                btNameInput = name
                                viewModel.setCarBluetoothName(name)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            colors = if (isActive) ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ) else ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            )
                        ) {
                            Icon(Icons.Default.DirectionsCar, contentDescription = null,
                                modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("设置 \"$name\" 为车载蓝牙")
                        }
                    }
                    Text("- 或 -", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(
                    value = btNameInput,
                    onValueChange = { btNameInput = it },
                    label = { Text("输入蓝牙名称") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (btNameInput.isNotBlank()) {
                    viewModel.setCarBluetoothName(btNameInput)
                }
                onDismiss()
            }) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}

private fun navigateToMap(context: android.content.Context, record: ParkRecord?) {
    if (record == null) return
    val lat = record.latitude
    val lng = record.longitude
    val label = "停车位置"

    val intents = mutableListOf<Intent>()

    val amap = Intent(Intent.ACTION_VIEW).apply {
        data = Uri.parse("androidamap://navi?sourceApplication=chenai&lat=$lat&lon=$lng&poiname=$label")
    }
    if (amap.resolveActivity(context.packageManager) != null) intents.add(amap)

    val baidu = Intent(Intent.ACTION_VIEW).apply {
        data = Uri.parse("baidumap://map/navi?location=$lat,$lng&coord_type=wgs84&type=BLK")
    }
    if (baidu.resolveActivity(context.packageManager) != null) intents.add(baidu)

    val google = Intent(Intent.ACTION_VIEW).apply {
        data = Uri.parse("google.navigation:q=$lat,$lng")
    }
    if (google.resolveActivity(context.packageManager) != null) intents.add(google)

    val geo = Intent(Intent.ACTION_VIEW).apply {
        data = Uri.parse("geo:$lat,$lng?q=$lat,$lng($label)")
    }
    intents.add(geo)

    if (intents.isNotEmpty()) {
        val chooser = Intent.createChooser(intents.last(), "选择导航应用")
        chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, intents.dropLast(1).toTypedArray())
        context.startActivity(chooser)
    }
}
