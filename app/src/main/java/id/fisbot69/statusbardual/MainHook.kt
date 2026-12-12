package id.fisbot69.statusbardual

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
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
                            val statusIconsId = root.resources.getIdentifier("statusIcons", "id", TARGET_PKG)
                            val foundById = if (statusIconsId != 0) root.findViewById<ViewGroup>(statusIconsId) else null
                            val netOnline = isNetworkValidated(root.context)

                            val treeInfo = (0 until root.childCount).map { idx ->
                                val c = root.getChildAt(idx)
                                val vg = c as? ViewGroup
                                if (vg != null && vg.childCount > 0) {
                                    val subs = (0 until vg.childCount).map { sIdx ->
                                        val sc = vg.getChildAt(sIdx)
                                        "${sc.javaClass.simpleName}(id=${sc.id})"
                                    }.joinToString(",")
                                    "$idx:${c.javaClass.simpleName}(id=${c.id})[$subs]"
                                } else {
                                    "$idx:${c.javaClass.simpleName}(id=${c.id})"
                                }
                            }.joinToString(" | ")

                            XposedBridge.log(
                                "StatusbarDual [$BUILD_AUTHOR]: netOnline=$netOnline foundStatusIcons=${foundById != null} :: $treeInfo"
                            )
                        } catch (t: Throwable) {
                            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: inspect err -> ${t.message}")
                        }
                    }
                }
            )
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: hook registered")
        } catch (t: Throwable) {
            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: hook failed -> ${t.message}")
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
