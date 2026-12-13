package id.fisbot69.statusbardual

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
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
        const val BUILD_TAG = "final_release"
        const val TARGET_PKG = "com.android.systemui"
        const val TAG_WIFI = "statusbardual_wifi"
        const val TAG_CELL = "statusbardual_cell"

        private val activeRoots: MutableSet<ViewGroup> =
            Collections.newSetFromMap(WeakHashMap<ViewGroup, Boolean>())

        @Volatile
        private var networkCallbackRegistered = false
        private var appContextRef: WeakReference<Context>? = null

        @Volatile
        private var lastLoggedState: Triple<Boolean, Boolean, String>? = null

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
                            refreshAllRoots(source = "onFinishInflate", forceLog = true)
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
                    runOnMain { refreshAllRoots(source = "net_available", forceLog = false) }
                }

                override fun onLost(network: Network) {
                    runOnMain { refreshAllRoots(source = "net_lost", forceLog = false) }
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    runOnMain { refreshAllRoots(source = "net_caps", forceLog = false) }
                }
            })
            networkCallbackRegistered = true
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: registerNetworkCallback err -> ${t.message}")
        }
    }

    private fun refreshAllRoots(source: String, forceLog: Boolean) {
        val ctx = appContextRef?.get()
        val (wifiConnected, cellConnected) = ctx?.let { checkNetworkTransports(it) } ?: (false to false)

        val currentState = Triple(wifiConnected, cellConnected, if (forceLog) source else "state")
        val prevState = lastLoggedState
        val stateChanged = prevState == null ||
            prevState.first != wifiConnected ||
            prevState.second != cellConnected ||
            forceLog

        if (stateChanged) {
            lastLoggedState = currentState
        }

        for (root in activeRoots.toList()) {
            applyIconsToRoot(root, wifiConnected, cellConnected, source, shouldLog = stateChanged)
        }
    }

    private fun applyIconsToRoot(
        root: ViewGroup,
        wifiConnected: Boolean,
        cellConnected: Boolean,
        source: String,
        shouldLog: Boolean
    ) {
        try {
            val ctx = root.context
            val wifiCandidates = listOf(
                "ic_statusbar_wifi",
                "ic_wifi_2",
                "ic_wifi_1",
                "ic_wifi_0",
                "stat_sys_wifi_signal_4"
            )
            val cellCandidates = listOf(
                "ic_4g_lte_plus_mobiledata_updated",
                "ic_4g_lte_mobiledata_updated",
                "ic_4g_mobiledata_updated",
                "ic_lte_mobiledata_updated",
                "ic_signal",
                "stat_sys_data_fully_connected_4g"
            )

            // Uji kanan bawah: marginEnd 48dp & 64dp, marginTop 18dp, ukuran 13dp
            val wifiVis = syncIcon(
                target = root,
                context = ctx,
                tagName = TAG_WIFI,
                drawableCandidates = wifiCandidates,
                visible = wifiConnected,
                gravity = Gravity.END or Gravity.TOP,
                marginEndDp = 48f,
                marginTopDp = 18f,
                iconSizeDp = 13f
            )
            val cellVis = syncIcon(
                target = root,
                context = ctx,
                tagName = TAG_CELL,
                drawableCandidates = cellCandidates,
                visible = cellConnected,
                gravity = Gravity.END or Gravity.TOP,
                marginEndDp = 64f,
                marginTopDp = 18f,
                iconSizeDp = 13f
            )

            if (shouldLog) {
                XposedBridge.log(
                    "StatusbarDual [$BUILD_AUTHOR]: src=$source wifi=$wifiVis cell=$cellVis"
                )
            }
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: applyIcons err -> ${t.message}")
        }
    }

    private fun buildLayoutParamsForParent(
        parent: ViewGroup,
        sizePx: Int,
        marginEndPx: Int,
        marginTopPx: Int,
        gravity: Int
    ): ViewGroup.LayoutParams {
        return when (parent) {
            is FrameLayout -> FrameLayout.LayoutParams(sizePx, sizePx).apply {
                this.gravity = gravity
                marginEnd = marginEndPx
                topMargin = marginTopPx
            }
            is LinearLayout -> LinearLayout.LayoutParams(sizePx, sizePx).apply {
                this.gravity = gravity
                marginEnd = marginEndPx
                topMargin = marginTopPx
            }
            else -> FrameLayout.LayoutParams(sizePx, sizePx).apply {
                this.gravity = gravity
                marginEnd = marginEndPx
                topMargin = marginTopPx
            }
        }
    }

    private fun resolveFirstDrawable(context: Context, names: List<String>): Int {
        for (name in names) {
            val id = context.resources.getIdentifier(name, "drawable", TARGET_PKG)
            if (id != 0) return id
        }
        return 0
    }

    private fun syncIcon(
        target: ViewGroup,
        context: Context,
        tagName: String,
        drawableCandidates: List<String>,
        visible: Boolean,
        gravity: Int,
        marginEndDp: Float,
        marginTopDp: Float,
        iconSizeDp: Float
    ): String {
        return try {
            val density = context.resources.displayMetrics.density
            val sizePx = (iconSizeDp * density).toInt().coerceAtLeast(16)
            val endMarginPx = (marginEndDp * density).toInt()
            val topMarginPx = (marginTopDp * density).toInt()

            var icon = target.findViewWithTag<ImageView>(tagName)
            if (icon == null) {
                icon = ImageView(context).apply {
                    tag = tagName
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    imageTintList = ColorStateList.valueOf(Color.WHITE)
                    elevation = 10f
                    layoutParams = buildLayoutParamsForParent(
                        parent = target,
                        sizePx = sizePx,
                        marginEndPx = endMarginPx,
                        marginTopPx = topMarginPx,
                        gravity = gravity
                    )
                }
                target.addView(icon)
            } else {
                icon.imageTintList = ColorStateList.valueOf(Color.WHITE)
                icon.layoutParams = buildLayoutParamsForParent(
                    parent = target,
                    sizePx = sizePx,
                    marginEndPx = endMarginPx,
                    marginTopPx = topMarginPx,
                    gravity = gravity
                )
            }

            val iconRes = resolveFirstDrawable(context, drawableCandidates)
            if (iconRes != 0) {
                icon.setImageResource(iconRes)
            } else {
                val badge = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.WHITE)
                }
                icon.setImageDrawable(badge)
            }

            icon.visibility = if (visible) View.VISIBLE else View.GONE
            icon.bringToFront()
            if (visible) "VISIBLE(res=$iconRes)" else "GONE"
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: syncIcon($tagName) err -> ${t.message}")
            "ERR"
        }
    }

    private fun checkNetworkTransports(context: Context): Pair<Boolean, Boolean> {
        var hasWifi = false
        var hasCell = false
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false to false
            val networks = cm.allNetworks
            for (net in networks) {
                val caps = cm.getNetworkCapabilities(net) ?: continue
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) hasWifi = true
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) hasCell = true
            }
        } catch (_: Throwable) {
        }
        return hasWifi to hasCell
    }
}
