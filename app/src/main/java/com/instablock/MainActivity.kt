package com.instablock

import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.instablock.receiver.InstaBlockDeviceAdminReceiver
import com.instablock.ui.theme.*

class MainActivity : ComponentActivity() {

    companion object {
        private const val REQUEST_CODE_ENABLE_ADMIN = 1001
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            InstaBlockTheme {
                MainScreen()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        checkAndRequestPermissions()
    }

    private fun checkAndRequestPermissions() {
        // Check Device Admin
        val devicePolicyManager = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(this, InstaBlockDeviceAdminReceiver::class.java)

        if (!devicePolicyManager.isAdminActive(adminComponent)) {
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    getString(R.string.device_admin_explanation)
                )
            }
            startActivityForResult(intent, REQUEST_CODE_ENABLE_ADMIN)
            return
        }

        // Check Accessibility Service
        if (!isAccessibilityServiceEnabled()) {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            startActivity(intent)
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val serviceName = "$packageName/${packageName}.service.InstaBlockAccessibilityService"
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val colonSplitter = TextUtils.SimpleStringSplitter(':')
        colonSplitter.setString(enabledServices)
        while (colonSplitter.hasNext()) {
            val componentName = colonSplitter.next()
            if (componentName.equals(serviceName, ignoreCase = true)) {
                return true
            }
        }
        return false
    }
}

@Composable
fun MainScreen() {
    val context = LocalContext.current

    val isAdminActive = remember {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val adminComponent = ComponentName(context, InstaBlockDeviceAdminReceiver::class.java)
        dpm.isAdminActive(adminComponent)
    }

    val isAccessibilityActive = remember {
        val serviceName = "${context.packageName}/${context.packageName}.service.InstaBlockAccessibilityService"
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: ""

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        var found = false
        while (splitter.hasNext()) {
            if (splitter.next().equals(serviceName, ignoreCase = true)) {
                found = true
                break
            }
        }
        found
    }

    val allActive = isAdminActive && isAccessibilityActive

    // Pulsing animation for the status indicator
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = EaseInOutCubic),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    val glowRadius by infiniteTransition.animateFloat(
        initialValue = 20f,
        targetValue = 40f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = EaseInOutCubic),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowRadius"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        DarkBackground,
                        DarkSurface,
                        DarkBackground
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp)
        ) {
            // Pulsing status indicator dot
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(80.dp)
            ) {
                // Outer glow
                Canvas(modifier = Modifier.size(80.dp)) {
                    val color = if (allActive) AccentGreen else Color(0xFFFF5252)
                    drawCircle(
                        color = color.copy(alpha = pulseAlpha * 0.2f),
                        radius = glowRadius * 1.5f,
                        center = center
                    )
                    drawCircle(
                        color = color.copy(alpha = pulseAlpha * 0.4f),
                        radius = glowRadius,
                        center = center
                    )
                }
                // Inner solid dot
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(
                            if (allActive) AccentGreen else Color(0xFFFF5252)
                        )
                )
            }

            Spacer(modifier = Modifier.height(40.dp))

            // Status card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 16.dp,
                        shape = RoundedCornerShape(16.dp),
                        ambientColor = if (allActive) AccentGreen.copy(alpha = 0.1f) else Color(0xFFFF5252).copy(alpha = 0.1f),
                        spotColor = if (allActive) AccentGreen.copy(alpha = 0.2f) else Color(0xFFFF5252).copy(alpha = 0.2f)
                    ),
                colors = CardDefaults.cardColors(
                    containerColor = CardBackground
                ),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (allActive) "SYSTEM ACTIVE" else "SETUP REQUIRED",
                        style = MaterialTheme.typography.headlineLarge,
                        color = if (allActive) AccentGreen else Color(0xFFFF5252),
                        fontWeight = FontWeight.Black,
                        letterSpacing = 3.sp,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Divider(
                        modifier = Modifier.fillMaxWidth(0.6f),
                        color = if (allActive) AccentGreen.copy(alpha = 0.3f)
                        else Color(0xFFFF5252).copy(alpha = 0.3f),
                        thickness = 1.dp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = if (allActive)
                            context.getString(R.string.status_active)
                        else
                            "Grant the required permissions to start blocking Instagram.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        lineHeight = 22.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Status rows
            StatusRow(
                label = "Device Administrator",
                isActive = isAdminActive
            )
            Spacer(modifier = Modifier.height(8.dp))
            StatusRow(
                label = "Accessibility Service",
                isActive = isAccessibilityActive
            )

            if (!allActive) {
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = "Permissions will be requested automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(48.dp))

            // Removal notice
            Text(
                text = "To remove: connect to PC via USB and use ADB.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary.copy(alpha = 0.25f),
                fontSize = 11.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun StatusRow(label: String, isActive: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(CardBackground.copy(alpha = 0.5f))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary
        )
        Text(
            text = if (isActive) "● Active" else "○ Inactive",
            style = MaterialTheme.typography.bodyMedium,
            color = if (isActive) AccentGreen else Color(0xFFFF5252),
            fontWeight = FontWeight.SemiBold
        )
    }
}
