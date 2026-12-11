package app.orchard.tv.vehicle

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.os.IBinder
import android.os.Parcel

/**
 * 深蓝 S07 车辆数据读取客户端。
 *
 * 直接与车机的 com.mega.car 服务做 AIDL Binder 事务，不需要任何权限
 * （依赖车机后门 persist.mega.car.userdebug=true，已在车机上持久化设置）。
 * 在没有该服务的设备（普通电视）上，read() 全部返回 null，卡片会自动隐藏。
 *
 * 用法：
 *   val client = VehicleDataClient(context)
 *   client.bind()
 *   client.read(VehicleDataClient.ID_SPEED)?.asFloat()
 *   client.unbind()
 */
class VehicleDataClient(context: Context) {

    companion object {
        private const val PKG = "com.mega.car"
        private const val CLS = "com.mega.car.MegaCarService"
        private const val TOKEN_CAR = "mega.car.ICar"
        private const val TOKEN_PROP = "mega.car.hardware.property.ICarProperty"
        private const val TX_GET_SERVICE = 1
        private const val TX_GET_PROPERTY = 4

        // 车辆属性 ID（来自 com.mega.car 的 mega.car.config 常量表，已在车机实测）
        const val ID_SPEED = 0x0400000B            // Float, km/h
        const val ID_GEAR = 0x0400000A             // Integer，P=0 / R=1 / N=2 / D=3
        const val ID_TOTAL_ODOMETER = 0x04000013   // Float, km
        const val ID_TRIP_ODOMETER = 0x04000022    // Float, km
        const val ID_RANGE_BY_SOC = 0x0500001E     // Float, km
        const val ID_AVG_CONSUMPTION = 0x0500004B  // Float, kWh/100km
        const val ID_TYRE_FL = 0x09000074          // Float, kPa
        const val ID_TYRE_FR = 0x09000075
        const val ID_TYRE_RL = 0x09000076
        const val ID_TYRE_RR = 0x09000077
        const val ID_TYRE_TEMP_FL = 0x09000078     // Float（当前无值）
        const val ID_TYRE_TEMP_FR = 0x09000079
        const val ID_TYRE_TEMP_RL = 0x0900007A
        const val ID_TYRE_TEMP_RR = 0x0900007B
    }

    data class Value(
        val propId: Int,
        val areaId: Int,
        val status: Int,
        val timestamp: Long,
        val value: Any?,
    ) {
        fun asFloat(default: Float = 0f): Float = (value as? Number)?.toFloat() ?: default
        fun asInt(default: Int = 0): Int = (value as? Number)?.toInt() ?: default
    }

    private val appContext = context.applicationContext

    @Volatile
    private var propBinder: IBinder? = null

    @Volatile
    private var bound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            propBinder = service?.let { resolvePropertyBinder(it) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            propBinder = null
        }

        override fun onBindingDied(name: ComponentName?) {
            propBinder = null
        }

        override fun onNullBinding(name: ComponentName?) {
            propBinder = null
        }
    }

    fun bind() {
        if (bound) return
        bound = try {
            appContext.bindService(
                Intent().setComponent(ComponentName(PKG, CLS)),
                connection,
                Context.BIND_AUTO_CREATE,
            )
        } catch (_: Throwable) {
            false
        }
    }

    fun unbind() {
        if (!bound) return
        bound = false
        try {
            appContext.unbindService(connection)
        } catch (_: Throwable) {
        }
        propBinder = null
    }

    val isReady: Boolean
        get() = propBinder?.isBinderAlive == true

    /** 读取一个车辆属性；null 表示未连接 / 无值 / 不支持的属性类型。 */
    fun read(propId: Int, areaId: Int = 0): Value? {
        val binder = propBinder ?: return null
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(TOKEN_PROP)
            data.writeInt(propId)
            data.writeInt(areaId)
            if (!binder.transact(TX_GET_PROPERTY, data, reply, 0)) return null
            reply.readException()
            if (reply.readInt() == 0) return null

            val pid = reply.readInt()
            val aid = reply.readInt()
            val status = reply.readInt()
            val timestamp = reply.readLong()
            val className = reply.readString()
            // 字符串/字节数组属性在服务端以 blob 写出，这里不支持
            if (className == "java.lang.String" || className == "[B") return null
            val loader = VehicleDataClient::class.java.classLoader
            val value = reply.readValue(loader)
            reply.readInt()        // mRelative
            reply.readValue(loader) // mExtension
            return Value(pid, aid, status, timestamp, value)
        } catch (_: Throwable) {
            return null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    private fun resolvePropertyBinder(car: IBinder): IBinder? {
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeInterfaceToken(TOKEN_CAR)
            data.writeString("property")
            if (!car.transact(TX_GET_SERVICE, data, reply, 0)) {
                null
            } else {
                reply.readException()
                reply.readStrongBinder()
            }
        } catch (_: Throwable) {
            null
        } finally {
            data.recycle()
            reply.recycle()
        }
    }
}
