package app.orchard.tv.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
 * 车辆信息卡片：车速 / 挡位 / 四轮胎压 / 总里程 / 续航 / 平均电耗。
 *
 * 叠加在首页右上角（状态胶囊下方）。车辆服务不可用（普通电视、或车机后门被清掉）时
 * 整张卡片不显示，不影响 Aerial 原有界面。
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
            .width(190.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Palette.Glass)
            .padding(horizontal = 13.dp, vertical = 11.dp),
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            BasicText(
                String.format(Locale.US, "%.0f", s.speedKmh),
                style = Type.LargeTitle.copy(fontSize = 32.sp),
            )
            Spacer(Modifier.width(5.dp))
            BasicText(
                "km/h",
                style = Type.Caption,
                modifier = Modifier.padding(bottom = 3.dp),
            )
            Spacer(Modifier.weight(1f))
            BasicText(
                gearLabel(s.gear),
                style = Type.LargeTitle.copy(fontSize = 22.sp),
            )
        }

        Spacer(Modifier.height(9.dp))

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            tyre("FL", s.tyresKpa[0])
            tyre("FR", s.tyresKpa[1])
            tyre("RL", s.tyresKpa[2])
            tyre("RR", s.tyresKpa[3])
        }

        Spacer(Modifier.height(7.dp))

        BasicText(
            String.format(
                Locale.US,
                "%.0f km · 续航 %.0f km · %.1f kWh/100km",
                s.odometerKm,
                s.rangeKm,
                s.consumption,
            ),
            style = Type.Caption.copy(fontSize = 9.sp),
        )
    }
}

/** 挡位编码：P=0、R=1、N=2、D=3（车机实测确认）。 */
private fun gearLabel(raw: Int): String = when (raw) {
    0 -> "P"
    1 -> "R"
    2 -> "N"
    3 -> "D"
    else -> if (raw < 0) "--" else raw.toString()
}

@Composable
private fun tyre(label: String, kpa: Float) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BasicText(label, style = Type.Caption.copy(fontSize = 8.sp))
        BasicText(
            if (kpa <= 0f) "--" else String.format(Locale.US, "%.2f", kpa / 100f),
            style = Type.Headline.copy(fontSize = 13.sp),
            modifier = Modifier.padding(vertical = 1.dp),
        )
        BasicText("bar", style = Type.Caption.copy(fontSize = 7.sp))
    }
}
