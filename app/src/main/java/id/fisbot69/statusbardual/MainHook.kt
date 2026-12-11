package id.fisbot69.statusbardual

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.content.res.XModuleResources
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.ref.WeakReference

class MainHook : IXposedHookZygoteInit, IXposedHookLoadPackage {

    companion object {
        const val BUILD_AUTHOR = "fisbot_69"
        const val TARGET_PKG = "com.android.systemui"
        private const val ICON_TAG = "duo_net_icon_fisbot_69"

        private var modulePath: String? = null
        private var receiverRegistered = false
        private var statusBarRef: WeakReference<ViewGroup>? = null
    }

    override fun initZygote(startupParam: IXposedHookZygoteInit.StartupParam) {
        modulePath = startupParam.modulePath
        XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: initZygote path=$modulePath")
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != TARGET_PKG) return

        XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: handleLoadPackage $TARGET_PKG")

        XposedHelpers.findAndHookMethod(
            Application::class.java,
            "onCreate",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    val app = param.thisObject as? Application ?: return
                    XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: SystemUI Application.onCreate (${app.packageName})")
                }
            }
        )

        hookAllMethodsByName(
            lpparam,
            "com.android.systemui.statusbar.phone.PhoneStatusBarView",
            "onAttachedToWindow"
        ) { param -> param.thisObject as? ViewGroup }

        hookAllMethodsByName(
            lpparam,
            "com.android.systemui.statusbar.phone.PhoneStatusBarView",
            "onFinishInflate"
        ) { param -> param.thisObject as? ViewGroup }

        hookAllMethodsByName(
            lpparam,
            "com.android.systemui.statusbar.phone.PhoneStatusBarViewController",
            "onViewAttached"
        ) { param ->
            try {
                XposedHelpers.getObjectField(param.thisObject, "mView") as? ViewGroup
            } catch (_: Throwable) {
                null
            }
        }
    }

    private fun hookAllMethodsByName(
        lpparam: XC_LoadPackage.LoadPackageParam,
        className: String,
        methodName: String,
        extractGroup: (XC_MethodHook.MethodHookParam) -> ViewGroup?
    ) {
        try {
            val targetClass = XposedHelpers.findClassIfExists(className, lpparam.classLoader)
            if (targetClass == null) {
                XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: class not found $className")
                return
            }
            val methods = targetClass.declaredMethods.filter { it.name == methodName }
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: hooking $className#$methodName (${methods.size})")
            for (method in methods) {
                XposedBridge.hookMethod(method, object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val container = extractGroup(param) ?: return
                        statusBarRef = WeakReference(container)
                        ensureReceiver(container.context.applicationContext ?: container.context)
                        attachOrUpdateIcon(container)
                    }
                })
            }
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: hook err $className#$methodName -> ${t.message}")
        }
    }

    private fun ensureReceiver(context: Context) {
        if (receiverRegistered) return
        receiverRegistered = true

        val uiHandler = Handler(Looper.getMainLooper())
        val filter = IntentFilter().apply {
            @Suppress("DEPRECATION")
            addAction(WifiManager.RSSI_CHANGED_ACTION)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            @Suppress("DEPRECATION")
            addAction(ConnectivityManager.CONNECTIVITY_ACTION)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
        }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                uiHandler.post {
                    statusBarRef?.get()?.let { attachOrUpdateIcon(it) }
                }
            }
        }

        context.registerReceiver(receiver, filter)
        XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: network receiver registered")
    }

    private fun attachOrUpdateIcon(rootView: ViewGroup) {
        val ctx = rootView.context
        val drawable = resolveCurrentNetworkDrawable(ctx) ?: return

        val containerId = rootView.resources.getIdentifier("statusIcons", "id", TARGET_PKG)
        val targetParent: ViewGroup = if (containerId != 0) {
            rootView.findViewById<ViewGroup>(containerId) ?: rootView
        } else {
            rootView
        }

        var iconView = targetParent.findViewWithTag<ImageView>(ICON_TAG)
        if (iconView == null) {
            val sizePx = TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                18f,
                ctx.resources.displayMetrics
            ).toInt().coerceAtLeast(1)

            iconView = ImageView(ctx).apply {
                tag = ICON_TAG
                layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    marginEnd = (sizePx / 4)
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            targetParent.addView(iconView, 0)
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: attached duo icon view")
        }

        iconView.setImageDrawable(drawable)
        iconView.imageTintList = ColorStateList.valueOf(Color.WHITE)
        iconView.visibility = View.VISIBLE
    }

    private fun resolveCurrentNetworkDrawable(context: Context): Drawable? {
        val path = modulePath ?: return null
        val modRes = XModuleResources.createInstance(path, null)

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
