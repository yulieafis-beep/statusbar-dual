package id.fisbot69.statusbardual

import android.content.Context
import android.content.res.XModuleResources
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.provider.Settings
import android.view.ViewGroup
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

class MainHook : IXposedHookZygoteInit, IXposedHookLoadPackage {

    companion object {
        const val BUILD_AUTHOR = "fisbot_69"
        const val TARGET_PKG = "com.android.systemui"
        private var modulePath: String? = null
    }

    override fun initZygote(startupParam: IXposedHookZygoteInit.StartupParam) {
        modulePath = startupParam.modulePath
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != TARGET_PKG) return

        XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: hooked $TARGET_PKG")

        XposedHelpers.findAndHookMethod(
            "com.android.systemui.statusbar.phone.PhoneStatusBarView",
            lpparam.classLoader,
            "onFinishInflate",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val statusBarView = param.thisObject as ViewGroup
                    val ctx = statusBarView.context
                    val resId = statusBarView.resources.getIdentifier(
                        "statusIcons",
                        "id",
                        TARGET_PKG
                    )
                    val iconsContainer = if (resId != 0) statusBarView.findViewById<ViewGroup>(resId) else null
                    val sampleDrawable = resolveCurrentNetworkDrawable(ctx)
                    XposedBridge.log(
                        "StatusbarDual [$BUILD_AUTHOR]: inflated, container=${iconsContainer != null}, drawableReady=${sampleDrawable != null}"
                    )
                }
            }
        )
    }

    private fun resolveCurrentNetworkDrawable(context: Context): Drawable? {
        val path = modulePath ?: return null
        val modRes = XModuleResources.createInstance(path, context.resources)

        val airplaneOn = Settings.Global.getInt(
            context.contentResolver,
            Settings.Global.AIRPLANE_MODE_ON,
            0
        ) == 1
        if (airplaneOn) {
            return modRes.getDrawable(R.drawable.duo_airplane, context.theme)
        }

        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val hasInternet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        val wm = context.applicationContext?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        @Suppress("DEPRECATION")
        val rssi = wm?.connectionInfo?.rssi ?: -127
        @Suppress("DEPRECATION")
        val level = WifiManager.calculateSignalLevel(rssi, 5).coerceIn(0, 4)

        val resName = if (hasInternet) {
            "duo_wifi_$level"
        } else {
            "duo_wifi_${level}_no_available"
        }
        val targetId = modRes.getIdentifier(resName, "drawable", BuildConfig.APPLICATION_ID)
        return if (targetId != 0) {
            modRes.getDrawable(targetId, context.theme)
        } else {
            modRes.getDrawable(R.drawable.duo_wifi_no_available, context.theme)
        }
    }
}
