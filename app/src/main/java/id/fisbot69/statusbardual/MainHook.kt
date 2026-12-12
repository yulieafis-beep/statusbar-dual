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

                            val lin = root.getChildAt(1) as? ViewGroup
                            val frameDetails = if (lin != null) {
                                (0 until lin.childCount).map { fIdx ->
                                    val fc = lin.getChildAt(fIdx)
                                    val fvg = fc as? ViewGroup
                                    if (fvg != null && fvg.childCount > 0) {
                                        val inner = (0 until fvg.childCount).map { iIdx ->
                                            val ic = fvg.getChildAt(iIdx)
                                            "${ic.javaClass.simpleName}(id=${ic.id})"
                                        }.joinToString(",")
                                        "F$fIdx:${fc.javaClass.simpleName}(id=${fc.id})[$inner]"
                                    } else {
                                        "F$fIdx:${fc.javaClass.simpleName}(id=${fc.id})"
                                    }
                                }.joinToString(" / ")
                            } else {
                                "no-lin1"
                            }

                            XposedBridge.log(
                                "StatusbarDual [$BUILD_AUTHOR]: netOnline=$netOnline foundStatusIcons=${foundById != null} :: $frameDetails"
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
