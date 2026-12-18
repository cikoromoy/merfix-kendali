package com.merfix.kendali.admin

import android.app.admin.DevicePolicyManager
import android.content.Context

object DeviceOwnerHelper {

    const val ADB_SET_OWNER =
        "adb shell dpm set-device-owner com.merfix.kendali/.admin.KendaliAdminReceiver"

    const val ADB_REMOVE_OWNER_DEBUG =
        "adb shell dpm remove-active-admin com.merfix.kendali/.admin.KendaliAdminReceiver"

    fun dpm(context: Context): DevicePolicyManager =
        context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

    fun isDeviceOwner(context: Context): Boolean =
        dpm(context).isDeviceOwnerApp(context.packageName)

    fun isAdminActive(context: Context): Boolean =
        dpm(context).isAdminActive(KendaliAdminReceiver.component(context))
}
