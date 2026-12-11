package id.fisbot69.statusbardual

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
                            val iconAreaId = root.resources.getIdentifier("system_icon_area", "id", TARGET_PKG)
                            val hasStatusIcons = statusIconsId != 0 && root.findViewById<ViewGroup>(statusIconsId) != null
                            val hasIconArea = iconAreaId != 0 && root.findViewById<ViewGroup>(iconAreaId) != null
                            XposedBridge.log(
                                "StatusbarDual [$BUILD_AUTHOR]: inflated | children=${root.childCount} | statusIcons=$hasStatusIcons ($statusIconsId) | system_icon_area=$hasIconArea ($iconAreaId)"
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
}
