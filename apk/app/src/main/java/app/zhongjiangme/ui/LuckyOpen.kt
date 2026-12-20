package app.zhongjiangme.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private data class Saying(val text: String, val author: String)

private val sayings = listOf(
    Saying("幸运是准备碰上了机会。", "塞涅卡"),
    Saying("机会只眷顾有准备的人。", "路易·巴斯德"),
    Saying("祸兮福之所倚，福兮祸之所伏。", "老子"),
    Saying("浅薄的人相信运气，坚强的人相信因果。", "爱默生"),
    Saying("命运不会改变我们，只会揭开我们。", "蒙田"),
    Saying("世上只有一种英雄主义，就是在认清生活真相之后依然热爱生活。", "罗曼·罗兰"),
    Saying("对未来的真正慷慨，是把一切献给现在。", "加缪"),
    Saying("知者不惑，仁者不忧，勇者不惧。", "孔子"),
    Saying("人生如逆旅，我亦是行人。", "苏轼"),
    Saying("生如夏花之绚烂，死如秋叶之静美。", "泰戈尔"),
)

@Composable
fun LuckyOpen(onFinish: () -> Unit) {
    val saying = remember { sayings.random() }
    LaunchedEffect(Unit) {
        delay(2800)
        onFinish()
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Canvas)
            .clickable(onClick = onFinish),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .fillMaxWidth(0.88f)
                .fillMaxHeight(0.8f)
                .clip(RoundedCornerShape(28.dp))
                .background(Active)
                .padding(horizontal = 36.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Text(
                saying.text,
                color = Ink,
                fontFamily = FontFamily.Serif,
                fontSize = 28.sp,
                lineHeight = 44.sp,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(36.dp))
            Text(
                saying.author,
                color = Muted,
                fontFamily = FontFamily.Serif,
                fontSize = 16.sp,
                letterSpacing = 2.sp,
            )
        }
    }
}
