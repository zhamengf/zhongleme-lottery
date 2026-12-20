package app.zhongjiangme.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.zhongjiangme.data.HistoryBet
import app.zhongjiangme.data.HistoryStore
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.data.PrizeResult
import app.zhongjiangme.data.ScannedSlip
import app.zhongjiangme.data.parseSlips
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private val missLines = listOf(
    "下次开奖，再来碰碰运气",
    "号码会变，心情要甜",
    "没中也算和幸运打过招呼",
    "留着期待下一期",
    "小期待，也是一天的甜",
)

private data class CheckedSlip(
    val gameName: String,
    val prize: PrizeResult?,
    val error: String?,
)

@Composable
fun ScanScreen(api: LotteryApi, onClose: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) {
        if (!granted) launcher.launch(Manifest.permission.CAMERA)
    }
    if (!granted) {
        Box(Modifier.fillMaxSize().background(Canvas).padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("需要相机才能扫彩票", fontWeight = FontWeight.SemiBold)
                PrimaryButton("允许相机", true, { launcher.launch(Manifest.permission.CAMERA) })
                GhostButton("返回", true, onClose)
            }
        }
        return
    }
    var capture by remember { mutableStateOf<ImageCapture?>(null) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var rows by remember { mutableStateOf<List<CheckedSlip>?>(null) }
    val scope = rememberCoroutineScope()
    val miss = remember { missLines.random() }

    if (rows != null) {
        ScanResult(rows!!, miss, onClose) {
            rows = null
            note = ""
        }
        return
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        CameraPreview(onReady = { capture = it }, onError = { note = it })
        IconButton(
            onClick = onClose,
            modifier = Modifier.statusBarsPadding().padding(8.dp).align(Alignment.TopStart),
        ) {
            Icon(Icons.Filled.Close, contentDescription = "关闭", tint = Color.White)
        }
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (note.isNotBlank()) Text(note, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center)
            if (busy) {
                CircularProgressIndicator(color = OnPrimary)
            } else {
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable {
                        val shot = capture ?: return@clickable
                        busy = true
                        note = ""
                        shot.takePicture(
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    val bitmap = image.toBitmap()
                                    image.close()
                                    scope.launch {
                                        try {
                                            val text = withContext(Dispatchers.Default) { readText(bitmap) }
                                            bitmap.recycle()
                                            val slips = parseSlips(text)
                                            if (slips.isEmpty()) {
                                                note = "没看清期号或号码，请对准彩票再拍一次"
                                            } else {
                                                val checked = withContext(Dispatchers.IO) { slips.map { check(api, it) } }
                                                withContext(Dispatchers.IO) { saveHistory(context, slips, checked) }
                                                rows = checked
                                            }
                                        } catch (e: Exception) {
                                            note = e.message ?: "识别失败"
                                        } finally {
                                            busy = false
                                        }
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    busy = false
                                    note = exception.message ?: "拍照失败"
                                }
                            },
                        )
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.size(58.dp).border(3.dp, Color.Black, CircleShape))
                }
            }
        }
    }
}

@Composable
private fun CameraPreview(onReady: (ImageCapture) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
    LaunchedEffect(owner) {
        try {
            val future = ProcessCameraProvider.getInstance(context)
            val provider = withContext(Dispatchers.IO) { future.get() }
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val imageCapture = ImageCapture.Builder().build()
            provider.unbindAll()
            provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
            onReady(imageCapture)
        } catch (e: Exception) {
            onError(e.message ?: "相机不可用")
        }
    }
}

@Composable
private fun ScanResult(rows: List<CheckedSlip>, missLine: String, onClose: () -> Unit, onAgain: () -> Unit) {
    val decided = rows.mapNotNull { it.prize }
    val won = decided.filter { it.band != "none" }
    val best = won.minOfOrNull { tierOf(it.name) } ?: 0
    Box(Modifier.fillMaxSize().background(Canvas)) {
        if (won.isNotEmpty()) PrizeConfetti(best)
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(if (won.isEmpty()) "核奖结果" else "恭喜中奖", fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "关闭") }
            }
            if (won.isEmpty() && decided.isNotEmpty()) {
                Text("很遗憾，您没有中奖", fontWeight = FontWeight.SemiBold, fontSize = 22.sp)
                Text(missLine, color = Muted, fontSize = 13.sp)
            }
            decided.firstOrNull()?.draw?.let { draw ->
                Text("第 ${draw.issue} 期 · ${draw.date}", color = Muted, fontSize = 13.sp)
                Balls(draw.main, draw.special)
            }
            rows.forEachIndexed { index, row ->
                val p = row.prize
                Panel {
                    Text("第 ${index + 1} 注 · ${row.gameName}", color = Muted, fontSize = 12.sp)
                    if (p == null) {
                        Text(row.error ?: "核奖失败", color = Danger)
                    } else {
                        val hit = p.band != "none"
                        Text(
                            if (hit) "${p.match}  ${p.name}" else "未中奖",
                            fontWeight = FontWeight.SemiBold,
                            color = if (!hit) Muted else if (p.band == "big") Danger else Primary,
                            fontSize = 18.sp,
                        )
                        if (hit) Text(p.prizeHint, color = Muted, fontSize = 13.sp)
                        Balls(p.betMain, p.betSpecial, p.draw.main.toSet(), p.draw.special.toSet())
                    }
                }
            }
            PrimaryButton(if (won.isEmpty()) "再扫一次" else "继续扫", true, onAgain, Modifier.fillMaxWidth())
        }
    }
}

private fun saveHistory(context: android.content.Context, slips: List<ScannedSlip>, rows: List<CheckedSlip>) {
    val now = System.currentTimeMillis()
    val items = slips.zip(rows).mapIndexedNotNull { index, (slip, row) ->
        val prize = row.prize ?: return@mapIndexedNotNull null
        HistoryBet(
            id = "$now-$index",
            time = now,
            game = slip.game,
            gameName = row.gameName,
            issue = prize.draw.issue.ifBlank { slip.issue },
            date = prize.draw.date,
            main = prize.betMain.ifEmpty { slip.main.map { it.toString() } },
            special = prize.betSpecial.ifEmpty { slip.special.map { it.toString() } },
            prizeName = prize.name,
            match = prize.match,
            prizeHint = prize.prizeHint,
            band = prize.band,
        )
    }
    HistoryStore(context).add(items)
}

private suspend fun check(api: LotteryApi, slip: ScannedSlip): CheckedSlip {
    val name = if (slip.game == "dlt") "大乐透" else "双色球"
    return try {
        CheckedSlip(name, api.prize(slip.game, slip.main, slip.special, slip.issue, ""), null)
    } catch (e: Exception) {
        CheckedSlip(name, null, e.message ?: "核奖失败")
    }
}

private fun tierOf(name: String): Int = when {
    name.startsWith("一等") -> 1
    name.startsWith("二等") -> 2
    name.startsWith("三等") -> 3
    name.startsWith("四等") -> 4
    name.startsWith("五等") -> 5
    name.startsWith("六等") -> 6
    name.startsWith("七等") -> 7
    else -> 8
}

private suspend fun readText(bitmap: android.graphics.Bitmap): String = suspendCancellableCoroutine { cont ->
    val image = InputImage.fromBitmap(bitmap, 0)
    val client = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    client.process(image)
        .addOnSuccessListener { cont.resume(it.text) }
        .addOnFailureListener { cont.resumeWithException(it) }
}
