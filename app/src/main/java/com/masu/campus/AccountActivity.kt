package com.masu.campus

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.masu.campus.ui.components.AvatarCropDialog
import com.masu.campus.ui.components.ExpandableImageDialog
import com.masu.campus.ui.components.MasuCard
import com.masu.campus.ui.components.MasuTopBar
import com.masu.campus.ui.components.centerFocusScale
import com.masu.campus.ui.components.decodeSampledAvatarBitmap
import com.masu.campus.ui.components.magneticPress
import com.masu.campus.ui.components.neumorphicSurface
import com.masu.campus.ui.theme.AppPalette
import com.masu.campus.ui.theme.AppTheme
import com.masu.campus.ui.theme.AppUiStyle
import com.masu.campus.ui.theme.ThemePrefs

class AccountActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val isDarkTheme = ThemePrefs.resolveForActivity(this, isSystemInDarkTheme())
            val uiStyle = remember { ThemePrefs.loadUiStyle(this) }
            AppTheme(darkTheme = isDarkTheme) {
                AccountScreen(
                    isDarkTheme = isDarkTheme,
                    uiStyle = uiStyle,
                    onBackClick = { finish() }
                )
            }
        }
    }
}

@Composable
fun AccountScreen(
    isDarkTheme: Boolean,
    uiStyle: AppUiStyle = AppUiStyle.MINIMAL,
    onBackClick: () -> Unit
) {
    val context = LocalContext.current
    val palette = AppPalette.of(isDarkTheme)
    val sharedPreferences = remember { context.getSharedPreferences("masu_user_prefs", Context.MODE_PRIVATE) }

    val deviceAccount = remember {
        val rawId = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID) ?: "UNKNOWN"
        val shortId = rawId.hashCode().toUInt().toString(16).uppercase()
        "MASU_DEV_$shortId"
    }

    var userName by remember { mutableStateOf(sharedPreferences.getString("user_name", deviceAccount) ?: deviceAccount) }
    var userAvatarUri by remember { mutableStateOf(sharedPreferences.getString("user_avatar_uri", "") ?: "") }
    var userAvatarEmoji by remember { mutableStateOf(sharedPreferences.getString("user_avatar_emoji", "🌲") ?: "🌲") }

    var avatarBitmap by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(userAvatarUri) {
        avatarBitmap = decodeSampledAvatarBitmap(context, userAvatarUri, reqSizePx = 256)
    }

    var showNameDialog by remember { mutableStateOf(false) }
    var showAvatarDialog by remember { mutableStateOf(false) }
    var showAvatarPreview by remember { mutableStateOf(false) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var tempNameInput by remember { mutableStateOf(userName) }

    val imageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            pendingCropUri = it
        }
    }

    Scaffold(
        containerColor = palette.containerBg,
        topBar = {
            MasuTopBar(
                title = "个人中心",
                isDarkTheme = isDarkTheme,
                onBackClick = onBackClick
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .size(92.dp)
                    .magneticPress(maxPullDp = 3f)
                    .neumorphicSurface(
                        isDarkTheme = isDarkTheme,
                        cornerRadius = 46.dp,
                        lightOffset = 3.dp,
                        darkOffset = 4.dp,
                        blurRadius = 7.dp
                    )
                    .clip(CircleShape)
                    .background(palette.accentBlue.copy(alpha = 0.18f))
                    .clickable { showAvatarDialog = true },
                contentAlignment = Alignment.Center
            ) {
                val decoded = avatarBitmap
                if (decoded != null) {
                    Image(
                        bitmap = decoded.asImageBitmap(),
                        contentDescription = "自定义头像",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(text = userAvatarEmoji, fontSize = 42.sp)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        tempNameInput = userName
                        showNameDialog = true
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = userName,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.titleText
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "修改名称",
                    tint = palette.descText,
                    modifier = Modifier.size(16.dp)
                )
            }

            Text(
                text = "点击头像或昵称可自定义校园档案",
                fontSize = 12.sp,
                color = palette.descText
            )

            Spacer(modifier = Modifier.height(4.dp))

            MasuCard(
                isDarkTheme = isDarkTheme,
                uiStyle = uiStyle,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AccountInfoRow(label = "设备绑定账号", value = deviceAccount, isDarkTheme = isDarkTheme)
                    HorizontalDivider(color = palette.divider, thickness = 0.6.dp)
                    AccountInfoRow(label = "账号类型", value = "普通用户", isDarkTheme = isDarkTheme)
                    HorizontalDivider(color = palette.divider, thickness = 0.6.dp)
                    AccountInfoRow(label = "绑定状态", value = "已绑定设备", isDarkTheme = isDarkTheme)
                }
            }
        }
    }

    if (showNameDialog) {
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = { Text("修改用户名称", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = tempNameInput,
                    onValueChange = { tempNameInput = it },
                    singleLine = true,
                    label = { Text("新名称") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (tempNameInput.isNotBlank()) {
                        userName = tempNameInput.trim()
                        sharedPreferences.edit().putString("user_name", userName).apply()
                        showNameDialog = false
                        Toast.makeText(context, "修改成功", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    if (showAvatarDialog) {
        AlertDialog(
            onDismissRequest = { showAvatarDialog = false },
            title = { Text("选择头像方式", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (avatarBitmap != null) {
                        OutlinedButton(
                            onClick = {
                                showAvatarDialog = false
                                showAvatarPreview = true
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("查看大图预览")
                        }
                    }

                    Button(
                        onClick = {
                            showAvatarDialog = false
                            imageLauncher.launch("image/*")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("从相册选择图片")
                    }

                    Text("或者选择默认表情头像：", fontSize = 13.sp, color = palette.descText)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        val emojis = listOf("🌲", "🎓", "🚀", "⭐", "💻", "🐱")
                        emojis.forEach { emoji ->
                            val isSelected = userAvatarUri.isBlank() && userAvatarEmoji == emoji
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .centerFocusScale(isFocused = isSelected, focusedScale = 1.12f, unfocusedScale = 0.94f)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) palette.accentBlue.copy(alpha = 0.32f)
                                        else palette.accentBlue.copy(alpha = 0.16f)
                                    )
                                    .clickable {
                                        userAvatarEmoji = emoji
                                        userAvatarUri = ""
                                        sharedPreferences.edit()
                                            .putString("user_avatar_emoji", emoji)
                                            .putString("user_avatar_uri", "")
                                            .apply()
                                        showAvatarDialog = false
                                        Toast.makeText(context, "头像已更新", Toast.LENGTH_SHORT).show()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAvatarDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }

    val previewBmp = avatarBitmap
    if (showAvatarPreview && previewBmp != null) {
        ExpandableImageDialog(
            title = userName,
            subtitle = "当前头像预览",
            painter = BitmapPainter(previewBmp.asImageBitmap()),
            contentDescription = "头像大图",
            isDarkTheme = isDarkTheme,
            onDismiss = { showAvatarPreview = false }
        )
    }

    pendingCropUri?.let { rawUri ->
        AvatarCropDialog(
            sourceUri = rawUri,
            isDarkTheme = isDarkTheme,
            onDismiss = { pendingCropUri = null },
            onCropped = { croppedUri ->
                userAvatarUri = croppedUri.toString()
                sharedPreferences.edit().putString("user_avatar_uri", userAvatarUri).apply()
                pendingCropUri = null
                Toast.makeText(context, "头像已裁剪并更新", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun AccountInfoRow(label: String, value: String, isDarkTheme: Boolean) {
    val palette = AppPalette.of(isDarkTheme)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = palette.descText
        )
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = palette.titleText
        )
    }
}
