package id.fisbot69.statusbardual

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
        const val TARGET_PKG = "com.android.systemui"
        const val TAG_VIEW = "statusbardual_f0_icon"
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
                                val visText = attachSafeIcon(innerFrame, root.context, netOnline)
                                XposedBridge.log(
                                    "StatusbarDual [$BUILD_AUTHOR]: netOnline=$netOnline attached in F0 children=${innerFrame.childCount} vis=$visText"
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

    private fun attachSafeIcon(target: FrameLayout, context: Context, netOnline: Boolean): String {
        return try {
            var icon = target.findViewWithTag<ImageView>(TAG_VIEW)
            if (icon == null) {
                icon = ImageView(context).apply {
                    tag = TAG_VIEW
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    imageTintList = ColorStateList.valueOf(Color.WHITE)
                }
                val sizePx = (16f * context.resources.displayMetrics.density).toInt().coerceAtLeast(24)
                val lp = FrameLayout.LayoutParams(sizePx, sizePx)
                target.addView(icon, lp)
            }
            val iconRes = context.resources.getIdentifier("stat_sys_wifi_signal_4", "drawable", TARGET_PKG)
            if (iconRes != 0) {
                icon.setImageResource(iconRes)
            }
            if (netOnline) {
                icon.visibility = View.VISIBLE
                "VISIBLE"
            } else {
                icon.visibility = View.GONE
                "GONE"
            }
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: addView err -> ${t.message}")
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
