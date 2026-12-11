package com.cliboard.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cliboard.app.core.AppContainer
import kotlinx.coroutines.launch

private val OledColorScheme = darkColorScheme(
    primary = Color(0xFF00E5FF),
    onPrimary = Color(0xFF000000),
    background = Color(0xFF000000),
    surface = Color(0xFF0E1116),
    onBackground = Color(0xFFF3F6FA),
    onSurface = Color(0xFFF3F6FA)
)

/**
 * Phase 1 dark OLED diagnostic shell verifying private ephemeral storage,
 * clipboard URI writes, and dual-layer TTL purge prior to Phase 2-5 UI milestones.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as CliboardApplication).appContainer

        setContent {
            MaterialTheme(colorScheme = OledColorScheme) {
                PhaseOneDiagnosticsScreen(container = container)
            }
        }
    }
}

@Composable
private fun PhaseOneDiagnosticsScreen(container: AppContainer) {
    val captures by container.ephemeralRepository
        .observeActiveCaptures()
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val prefs by container.preferencesRepository
        .preferencesFlow
        .collectAsStateWithLifecycle(initialValue = com.cliboard.app.data.preferences.UserPreferences())
    val scope = rememberCoroutineScope()
    var statusMessage by remember { mutableStateOf("Ready — 100% offline, zero MediaStore writes.") }

    val totalKb = captures.sumOf { it.sizeBytes } / 1024L

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF000000))
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "CLIBOARD",
            color = Color(0xFF00E5FF),
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 2.sp
        )
        Text(
            text = "Phase 1 Core · Flavor: ${FlavorCapabilities.distributionChannel.uppercase()} · Offline Verified",
            color = Color(0xFF8B949E),
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0E1116), RoundedCornerShape(12.dp))
                .border(1.dp, Color(0xFF242B35), RoundedCornerShape(12.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Ephemeral Vault",
                color = Color(0xFFF3F6FA),
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp
            )
            Text(
                text = "Active captures: ${captures.size}  |  Size: $totalKb KB  |  TTL: ${prefs.ttlHours}h",
                color = Color(0xFF00E5FF),
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp
            )
            Text(
                text = statusMessage,
                color = Color(0xFF9BA7B4),
                fontSize = 13.sp
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    scope.launch {
                        val sample = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
                        Canvas(sample).drawColor(AndroidColor.rgb(0, 229, 255))
                        val saved = container.ephemeralRepository.saveBitmap(
                            bitmap = sample,
                            recycleSource = true
                        )
                        val uri = container.clipboardWriter.writeCapture(
                            capture = saved,
                            maskSystemPreview = prefs.maskClipboardPreview
                        )
                        statusMessage = "Copied ${saved.fileName} ($uri)"
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF00E5FF),
                    contentColor = Color(0xFF000000)
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("Test Snap & Copy", fontWeight = FontWeight.SemiBold)
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        val report = container.ephemeralRepository.runPurgeNow()
                        statusMessage =
                            "Sweep done: expired=${report.expiredRemoved}, lru=${report.lruEvicted}, orphans=${report.orphanFilesRemoved}"
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Run Purge", color = Color(0xFFF3F6FA))
            }
        }
    }
}
