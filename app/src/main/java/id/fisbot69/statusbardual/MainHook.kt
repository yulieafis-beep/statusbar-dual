package id.fisbot69.statusbardual

import android.content.res.ColorStateList
import android.graphics.Color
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

class MainHook : IXposedHookZygoteInit, IXposedHookLoadPackage {

    companion object {
        const val BUILD_AUTHOR = "fisbot_69"
        const val TARGET_PKG = "com.android.systemui"
        private const val ICON_TAG = "statusbar_dual_icon_fisbot_69"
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
                            val parent = if (statusIconsId != 0) {
                                root.findViewById<ViewGroup>(statusIconsId) ?: root
                            } else {
                                root
                            }

                            var iconView = parent.findViewWithTag<ImageView>(ICON_TAG)
                            if (iconView == null) {
                                val sizePx = TypedValue.applyDimension(
                                    TypedValue.COMPLEX_UNIT_DIP,
                                    16f,
                                    root.resources.displayMetrics
                                ).toInt().coerceAtLeast(1)

                                iconView = ImageView(root.context).apply {
                                    tag = ICON_TAG
                                    layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                                        gravity = Gravity.CENTER_VERTICAL
                                        marginEnd = (sizePx / 4)
                                    }
                                    scaleType = ImageView.ScaleType.FIT_CENTER
                                    imageTintList = ColorStateList.valueOf(Color.WHITE)
                                }
                                parent.addView(iconView, 0)
                            }

                            val defaultIconId = root.resources.getIdentifier(
                                "stat_sys_wifi_signal_4",
                                "drawable",
                                TARGET_PKG
                            )
                            if (defaultIconId != 0) {
                                iconView.setImageResource(defaultIconId)
                            }
                            iconView.visibility = View.VISIBLE
                            XposedBridge.log(
                                "StatusbarDual [$BUILD_AUTHOR]: icon attached/updated in parent=${parent.javaClass.simpleName} children=${parent.childCount}"
                            )
                        } catch (t: Throwable) {
                            XposedBridge.log("StatusbarDual [$BUILD_AUTHOR]: attach err -> ${t.message}")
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
