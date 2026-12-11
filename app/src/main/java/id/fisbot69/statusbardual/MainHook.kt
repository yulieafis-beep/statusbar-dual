package id.fisbot69.statusbardual

import android.view.ViewGroup
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

class MainHook : IXposedHookLoadPackage {

    companion object {
        const val BUILD_AUTHOR = "fisbot_69"
        const val TARGET_PKG = "com.android.systemui"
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
                    val resId = statusBarView.resources.getIdentifier(
                        "statusIcons",
                        "id",
                        TARGET_PKG
                    )
                    val iconsContainer = if (resId != 0) statusBarView.findViewById<ViewGroup>(resId) else null
                    XposedBridge.log(
                        "StatusbarDual [$BUILD_AUTHOR]: PhoneStatusBarView inflated, statusIcons found=${iconsContainer != null}"
                    )
                }
            }
        )
    }
}
