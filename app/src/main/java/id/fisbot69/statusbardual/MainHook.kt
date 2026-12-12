package id.fisbot69.statusbardual

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.IXposedHookZygoteInit
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

class MainHook : IXposedHookZygoteInit, IXposedHookLoadPackage {

    companion object {
        const val BUILD_AUTHOR = "fisbot_69"
        const val BUILD_TAG = "root_kids_v2"
        const val TARGET_PKG = "com.android.systemui"
        const val TAG_PRIMARY = "statusbardual_top_primary"
        const val TAG_SECONDARY = "statusbardual_top_secondary"
    }

    override fun initZygote(startupParam: IXposedHookZygoteInit.StartupParam) {
        try {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: initZygote ok")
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
                            val netOnline = isNetworkValidated(root.context)
                            val lin = root.getChildAt(1) as? ViewGroup
                            val f0 = lin?.getChildAt(0) as? FrameLayout
                            val innerFrame = f0?.getChildAt(0) as? FrameLayout

                            if (innerFrame != null) {
                                val primaryVis = syncIcon(
                                    target = innerFrame,
                                    context = root.context,
                                    tagName = TAG_PRIMARY,
                                    drawableName = "stat_sys_wifi_signal_4",
                                    visible = netOnline,
                                    gravity = Gravity.START or Gravity.CENTER_VERTICAL,
                                    offsetStartDp = 0f
                                )
                                val secondaryVis = syncIcon(
                                    target = innerFrame,
                                    context = root.context,
                                    tagName = TAG_SECONDARY,
                                    drawableName = "stat_sys_data_fully_connected_4g",
                                    visible = netOnline,
                                    gravity = Gravity.START or Gravity.CENTER_VERTICAL,
                                    offsetStartDp = 18f
                                )
                                XposedBridge.log(
                                    "StatusbarDual [$BUILD_AUTHOR]: netOnline=$netOnline children=${innerFrame.childCount} primary=$primaryVis secondary=$secondaryVis"
                                )
                            } else {
                                XposedBridge.log(
                                    "StatusbarDual [$BUILD_AUTHOR]: netOnline=$netOnline innerFrame missing"
                                )
                            }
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

    private fun syncIcon(
        target: FrameLayout,
        context: Context,
        tagName: String,
        drawableName: String,
        visible: Boolean,
        gravity: Int,
        offsetStartDp: Float
    ): String {
        return try {
            var icon = target.findViewWithTag<ImageView>(tagName)
            if (icon == null) {
                val density = context.resources.displayMetrics.density
                val sizePx = (16f * density).toInt().coerceAtLeast(24)
                val startMarginPx = (offsetStartDp * density).toInt()
                icon = ImageView(context).apply {
                    tag = tagName
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    imageTintList = ColorStateList.valueOf(Color.YELLOW)
                    layoutParams = FrameLayout.LayoutParams(sizePx, sizePx, gravity).apply {
                        marginStart = startMarginPx
                    }
                }
                target.addView(icon)
            }
            val iconRes = context.resources.getIdentifier(drawableName, "drawable", TARGET_PKG)
            if (iconRes != 0) {
                icon.setImageResource(iconRes)
            }
            icon.visibility = if (visible) View.VISIBLE else View.GONE
            if (visible) "VISIBLE" else "GONE"
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: syncIcon($tagName) err -> ${t.message}")
            "ERR"
        }
    }

    private fun isNetworkValidated(context: Context): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val net = cm?.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Throwable) {
            false
        }
    }
}
