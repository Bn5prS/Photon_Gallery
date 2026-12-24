package com.inferno.gallery.ui.utils

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.inferno.gallery.R

enum class AppIconOption(
    val aliasClassName: String,
    @StringRes val labelRes: Int,
    @DrawableRes val bgRes: Int,
    @DrawableRes val fgRes: Int
) {
    DEFAULT(
        aliasClassName = "com.inferno.gallery.MainActivityDefault",
        labelRes = R.string.app_icon_default,
        bgRes = R.drawable.ic_launcher_background,
        fgRes = R.drawable.ic_launcher_foreground
    ),
    CLASSIC_FRAME(
        aliasClassName = "com.inferno.gallery.MainActivityClassicFrame",
        labelRes = R.string.app_icon_classic_frame,
        bgRes = R.drawable.ic_launcher_bg_classic_frame,
        fgRes = R.drawable.ic_launcher_fg_classic_frame
    ),
    COOKIE12(
        aliasClassName = "com.inferno.gallery.MainActivityCookie12",
        labelRes = R.string.app_icon_cookie12,
        bgRes = R.drawable.ic_launcher_bg_cookie12,
        fgRes = R.drawable.ic_launcher_fg_cookie12
    ),
    IRIS(
        aliasClassName = "com.inferno.gallery.MainActivityIris",
        labelRes = R.string.app_icon_iris,
        bgRes = R.drawable.ic_launcher_bg_iris,
        fgRes = R.drawable.ic_launcher_fg_iris
    ),
    RINGS(
        aliasClassName = "com.inferno.gallery.MainActivityRings",
        labelRes = R.string.app_icon_rings,
        bgRes = R.drawable.ic_launcher_bg_rings,
        fgRes = R.drawable.ic_launcher_fg_rings
    )
}

object AppIconHelper {
    fun getCurrentAppIcon(context: Context): AppIconOption {
        val pm = context.packageManager
        val pkg = context.packageName
        for (option in AppIconOption.entries) {
            val state = pm.getComponentEnabledSetting(ComponentName(pkg, option.aliasClassName))
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return option
            }
        }
        return AppIconOption.DEFAULT
    }

    fun setAppIcon(context: Context, target: AppIconOption) {
        val pm = context.packageManager
        val pkg = context.packageName
        // Enable the new launcher alias first so the launcher always sees at least one active entry.
        pm.setComponentEnabledSetting(
            ComponentName(pkg, target.aliasClassName),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP
        )
        for (option in AppIconOption.entries) {
            if (option != target) {
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, option.aliasClassName),
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }
    }
}
