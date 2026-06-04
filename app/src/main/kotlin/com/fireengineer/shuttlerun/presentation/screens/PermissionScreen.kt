package com.fireengineer.shuttlerun.presentation.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.wear.compose.material.*
import com.fireengineer.shuttlerun.presentation.theme.*

/**
 * Runtime Permission 요청 화면.
 * GPS + Body Sensors 권한을 요청하고, 승인되면 onGranted 콜백.
 */
@Composable
fun PermissionScreen(
    onGranted: () -> Unit
) {
    val context = LocalContext.current

    // WHY(audit 2026-06-03): GPS 미사용(setIsGpsEnabled(false)) → 위치 권한 제거.
    // HR(BODY_SENSORS) + 걸음(ACTIVITY_RECOGNITION)만 요청.
    val permissions = arrayOf(
        Manifest.permission.BODY_SENSORS,
        Manifest.permission.ACTIVITY_RECOGNITION
    )

    var allGranted by remember {
        mutableStateOf(permissions.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        })
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        allGranted = results.values.all { it }
    }

    LaunchedEffect(allGranted) {
        if (allGranted) onGranted()
    }

    if (!allGranted) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBackground),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = "권한 필요",
                    style = WatchTypography.titleLarge,
                    color = FireOrange,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "심박수 측정을 위해\n권한이 필요합니다",
                    style = WatchTypography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { launcher.launch(permissions) },
                    colors = ButtonDefaults.buttonColors(backgroundColor = FireOrange)
                ) {
                    Text("허용", style = WatchTypography.titleMedium)
                }
            }
        }
    }
}
