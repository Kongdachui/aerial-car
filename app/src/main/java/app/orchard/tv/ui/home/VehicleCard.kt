package app.orchard.tv.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.orchard.tv.ui.theme.Palette
import app.orchard.tv.ui.theme.Type
import app.orchard.tv.vehicle.VehicleDataClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

private data class VehicleSample(
    val speedKmh: Float,
    val gear: Int,
    val odometerKm: Float,
    val rangeKm: Float,
    val consumption: Float,
    val tyresKpa: List<Float>,
)

private suspend fun readSample(client: VehicleDataClient): VehicleSample? = withContext(Dispatchers.IO) {
    if (!client.isReady) return@withContext null
    val speed = client.read(VehicleDataClient.ID_SPEED) ?: return@withContext null
    VehicleSample(
        speedKmh = speed.asFloat(),
        gear = client.read(VehicleDataClient.ID_GEAR)?.asInt(-1) ?: -1,
        odometerKm = client.read(VehicleDataClient.ID_TOTAL_ODOMETER)?.asFloat() ?: 0f,
        rangeKm = client.read(VehicleDataClient.ID_RANGE_BY_SOC)?.asFloat() ?: 0f,
        consumption = client.read(VehicleDataClient.ID_AVG_CONSUMPTION)?.asFloat() ?: 0f,
        tyresKpa = listOf(
            client.read(VehicleDataClient.ID_TYRE_FL)?.asFloat() ?: 0f,
            client.read(VehicleDataClient.ID_TYRE_FR)?.asFloat() ?: 0f,
            client.read(VehicleDataClient.ID_TYRE_RL)?.asFloat() ?: 0f,
            client.read(VehicleDataClient.ID_TYRE_RR)?.asFloat() ?: 0f,
        ),
    )
}

/**
 * 车辆信息卡片：车速/挡位 + 车模型四轮胎压 + 续航/总里程/平均电耗。
 *
 * 叠在首页左上角（时钟下方）。车辆服务不可用（普通电视、或车机后门被清掉）时整张卡片不显示。
 */
@Composable
fun VehicleCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val client = remember { VehicleDataClient(context) }
    DisposableEffect(client) {
        client.bind()
        onDispose { client.unbind() }
    }

    var sample by remember { mutableStateOf<VehicleSample?>(null) }
    LaunchedEffect(client) {
        while (true) {
            sample = readSample(client)
            delay(500)
        }
    }

    val s = sample ?: return

    Column(
        modifier
            .width(176.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.Glass)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        // 车速 + 挡位
        Row(verticalAlignment = Alignment.Bottom) {
            BasicText(
                String.format(Locale.US, "%.0f", s.speedKmh),
                style = Type.LargeTitle.copy(fontSize = 34.sp),
            )
            Spacer(Modifier.width(4.dp))
            BasicText(
                "km/h",
                style = Type.Caption,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                BasicText(
                    gearLabel(s.gear),
                    style = Type.LargeTitle.copy(fontSize = 22.sp),
                )
                BasicText("挡位", style = Type.Caption.copy(fontSize = 7.sp))
            }
        }

        Spacer(Modifier.height(4.dp))

        // 车模 + 四轮胎压（标在对应轮胎位置）
        Box(Modifier.fillMaxWidth().height(62.dp)) {
            CarDiagram(
                modifier = Modifier.align(Alignment.Center).size(30.dp, 54.dp),
            )
            TyreValue(
                label = "FL",
                kpa = s.tyresKpa[0],
                modifier = Modifier.align(Alignment.TopStart),
                alignment = Alignment.Start,
            )
            TyreValue(
                label = "FR",
                kpa = s.tyresKpa[1],
                modifier = Modifier.align(Alignment.TopEnd),
                alignment = Alignment.End,
            )
            TyreValue(
                label = "RL",
                kpa = s.tyresKpa[2],
                modifier = Modifier.align(Alignment.BottomStart),
                alignment = Alignment.Start,
            )
            TyreValue(
                label = "RR",
                kpa = s.tyresKpa[3],
                modifier = Modifier.align(Alignment.BottomEnd),
                alignment = Alignment.End,
            )
        }

        Spacer(Modifier.height(3.dp))

        // 续航 / 总里程
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            infoItem("续航", "${formatKm(s.rangeKm)} km")
            infoItem("总里程", "${formatKm(s.odometerKm)} km")
        }

        Spacer(Modifier.height(3.dp))
        infoItem("平均电耗", String.format(Locale.US, "%.1f kWh/100km", s.consumption))
    }
}

/** 俯视车模：车身 + 四个轮子。 */
@Composable
private fun CarDiagram(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val body = Palette.SecondaryLabel.copy(alpha = 0.30f)
        val glass = Color.White.copy(alpha = 0.14f)
        val wheel = Palette.SecondaryLabel.copy(alpha = 0.85f)
        // 车身
        drawRoundRect(
            color = body,
            topLeft = Offset(w * 0.22f, h * 0.02f),
            size = Size(w * 0.56f, h * 0.96f),
            cornerRadius = CornerRadius(w * 0.26f),
            style = Stroke(width = 1.2.dp.toPx()),
        )
        // 前风挡
        drawRoundRect(
            color = glass,
            topLeft = Offset(w * 0.30f, h * 0.16f),
            size = Size(w * 0.40f, h * 0.13f),
            cornerRadius = CornerRadius(w * 0.10f),
        )
        // 后风挡
        drawRoundRect(
            color = glass,
            topLeft = Offset(w * 0.30f, h * 0.70f),
            size = Size(w * 0.40f, h * 0.10f),
            cornerRadius = CornerRadius(w * 0.08f),
        )
        // 四个轮子
        val wheelW = w * 0.10f
        val wheelH = h * 0.17f
        val leftX = w * 0.10f
        val rightX = w * 0.80f
        val topY = h * 0.16f
        val bottomY = h * 0.67f
        drawRoundRect(color = wheel, topLeft = Offset(leftX, topY), size = Size(wheelW, wheelH), cornerRadius = CornerRadius(wheelW * 0.5f))
        drawRoundRect(color = wheel, topLeft = Offset(rightX, topY), size = Size(wheelW, wheelH), cornerRadius = CornerRadius(wheelW * 0.5f))
        drawRoundRect(color = wheel, topLeft = Offset(leftX, bottomY), size = Size(wheelW, wheelH), cornerRadius = CornerRadius(wheelW * 0.5f))
        drawRoundRect(color = wheel, topLeft = Offset(rightX, bottomY), size = Size(wheelW, wheelH), cornerRadius = CornerRadius(wheelW * 0.5f))
    }
}

@Composable
private fun TyreValue(label: String, kpa: Float, modifier: Modifier = Modifier, alignment: Alignment.Horizontal) {
    Column(modifier, horizontalAlignment = alignment) {
        BasicText(label, style = Type.Caption.copy(fontSize = 7.sp))
        BasicText(
            if (kpa <= 0f) "--" else String.format(Locale.US, "%.2f", kpa / 100f),
            style = Type.Headline.copy(fontSize = 13.sp),
        )
    }
}

@Composable
private fun infoItem(name: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(name, style = Type.Caption.copy(fontSize = 8.sp))
        Spacer(Modifier.width(3.dp))
        BasicText(value, style = Type.Headline.copy(fontSize = 10.sp))
    }
}

private fun formatKm(km: Float): String = String.format(Locale.US, "%.0f", km)

/** 挡位编码：P=0、R=1、N=2、D=3（车机实测确认）。 */
private fun gearLabel(raw: Int): String = when (raw) {
    0 -> "P"
    1 -> "R"
    2 -> "N"
    3 -> "D"
    else -> if (raw < 0) "--" else raw.toString()
}
