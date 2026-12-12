package id.fisbot69.statusbardual

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import java.lang.ref.WeakReference
import java.util.Collections
import java.util.WeakHashMap

class MainHook : IXposedHookZygoteInit, IXposedHookLoadPackage {

    companion object {
        const val BUILD_AUTHOR = "fisbot_69"
        const val BUILD_TAG = "root_kids_v4"
        const val TARGET_PKG = "com.android.systemui"
        const val TAG_PRIMARY = "statusbardual_top_primary"
        const val TAG_SECONDARY = "statusbardual_top_secondary"

        private val activeRoots: MutableSet<ViewGroup> =
            Collections.newSetFromMap(WeakHashMap<ViewGroup, Boolean>())

        @Volatile
        private var networkCallbackRegistered = false
        private var appContextRef: WeakReference<Context>? = null

        private fun runOnMain(block: () -> Unit) {
            try {
                val looper = Looper.getMainLooper()
                if (looper != null) {
                    Handler(looper).post {
                        try {
                            block()
                        } catch (t: Throwable) {
                            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: main post err -> ${t.message}")
                        }
                    }
                    return
                }
            } catch (_: Throwable) {
            }
            try {
                block()
            } catch (t: Throwable) {
                XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: direct run err -> ${t.message}")
            }
        }
    }

    override fun initZygote(startupParam: IXposedHookZygoteInit.StartupParam) {
        try {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR/$BUILD_TAG]: initZygote ok")
        } catch (_: Throwable) {
        }
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != TARGET_PKG) return

        try {
            XposedHelpers.findAndHookMethod(
                "com.android.systemui.statusbar.phone.PhoneStatusBarView",
                lpparam.classLoader,
                "onFinishInflate",
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            val root = param.thisObject as? ViewGroup ?: return
                            val ctx = root.context.applicationContext ?: root.context
                            appContextRef = WeakReference(ctx)
                            activeRoots.add(root)

                            ensureNetworkCallback(ctx)
                            refreshAllRoots(source = "onFinishInflate")
                        } catch (t: Throwable) {
                            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: hook action err -> ${t.message}")
                        }
                    }
                }
            )
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: hook registered")
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: hook failed -> ${t.message}")
        }
    }

    private fun ensureNetworkCallback(context: Context) {
        if (networkCallbackRegistered) return
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()

            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    runOnMain { refreshAllRoots(source = "net_available") }
                }

                override fun onLost(network: Network) {
                    runOnMain { refreshAllRoots(source = "net_lost") }
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    runOnMain { refreshAllRoots(source = "net_caps") }
                }
            })
            networkCallbackRegistered = true
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: registerNetworkCallback err -> ${t.message}")
        }
    }

    private fun refreshAllRoots(source: String) {
        val ctx = appContextRef?.get()
        val netOnline = ctx?.let { isNetworkOnline(it) } ?: false

        for (root in activeRoots.toList()) {
            applyIconsToRoot(root, netOnline, source)
        }
    }

    private fun applyIconsToRoot(root: ViewGroup, netOnline: Boolean, source: String) {
        try {
            val ctx = root.context
            val primaryVis = syncIcon(
                target = root,
                context = ctx,
                tagName = TAG_PRIMARY,
                drawableName = "stat_sys_wifi_signal_4",
                fallbackColor = Color.YELLOW,
                visible = netOnline,
                gravity = Gravity.START or Gravity.CENTER_VERTICAL,
                offsetStartDp = 180f
            )
            val secondaryVis = syncIcon(
                target = root,
                context = ctx,
                tagName = TAG_SECONDARY,
                drawableName = "stat_sys_data_fully_connected_4g",
                fallbackColor = Color.CYAN,
                visible = netOnline,
                gravity = Gravity.START or Gravity.CENTER_VERTICAL,
                offsetStartDp = 210f
            )

            val rKids = (0 until root.childCount).joinToString(",") { i ->
                val ch = root.getChildAt(i)
                "${i}:${ch::class.java.simpleName}(${ch.visibility})"
            }
            XposedBridge.log(
                "StatusbarDual [$BUILD_AUTHOR]: src=$source netOnline=$netOnline root=${root::class.java.simpleName} primary=$primaryVis secondary=$secondaryVis rootKids=[$rKids]"
            )
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: applyIcons err -> ${t.message}")
        }
    }

    private fun buildLayoutParamsForParent(
        parent: ViewGroup,
        sizePx: Int,
        offsetStartPx: Int,
        gravity: Int
    ): ViewGroup.LayoutParams {
        return when (parent) {
            is FrameLayout -> FrameLayout.LayoutParams(sizePx, sizePx).apply {
                this.gravity = gravity
                marginStart = offsetStartPx
            }
            is LinearLayout -> LinearLayout.LayoutParams(sizePx, sizePx).apply {
                this.gravity = gravity
                marginStart = offsetStartPx
            }
            else -> FrameLayout.LayoutParams(sizePx, sizePx).apply {
                this.gravity = gravity
                marginStart = offsetStartPx
            }
        }
    }

    private fun syncIcon(
        target: ViewGroup,
        context: Context,
        tagName: String,
        drawableName: String,
        fallbackColor: Int,
        visible: Boolean,
        gravity: Int,
        offsetStartDp: Float
    ): String {
        return try {
            val density = context.resources.displayMetrics.density
            val sizePx = (24f * density).toInt().coerceAtLeast(36)
            val startMarginPx = (offsetStartDp * density).toInt()

            var icon = target.findViewWithTag<ImageView>(tagName)
            if (icon == null) {
                icon = ImageView(context).apply {
                    tag = tagName
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    imageTintList = ColorStateList.valueOf(fallbackColor)
                    elevation = 10f
                    layoutParams = buildLayoutParamsForParent(
                        parent = target,
                        sizePx = sizePx,
                        offsetStartPx = startMarginPx,
                        gravity = gravity
                    )
                }
                target.addView(icon)
            } else {
                icon.layoutParams = buildLayoutParamsForParent(
                    parent = target,
                    sizePx = sizePx,
                    offsetStartPx = startMarginPx,
                    gravity = gravity
                )
            }

            val iconRes = context.resources.getIdentifier(drawableName, "drawable", TARGET_PKG)
            if (iconRes != 0) {
                icon.setImageResource(iconRes)
            } else {
                icon.setImageDrawable(ColorDrawable(Color.WHITE))
            }

            icon.visibility = if (visible) View.VISIBLE else View.GONE
            icon.bringToFront()
            if (visible) "VISIBLE" else "GONE"
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: syncIcon($tagName) err -> ${t.message}")
            "ERR"
        }
    }

    private fun isNetworkOnline(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val activeNet = cm?.activeNetwork
            val caps = activeNet?.let { cm.getNetworkCapabilities(it) }
            if (caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                return true
            }

            val allNets = cm?.allNetworks ?: return false
            allNets.any { net ->
                val c = cm.getNetworkCapabilities(net)
                c != null && c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        } catch (_: Throwable) {
            false
        }
    }
}
