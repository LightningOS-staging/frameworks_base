/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.packageinstaller.v2.model

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.PermissionInfo

data class InstallDetails(
    val versionName: String? = null,
    val installedVersionName: String? = null,
    val sizeBytes: Long = 0,
    val sourceLabel: CharSequence? = null,
    val permissionLabels: List<CharSequence> = emptyList(),
) {
    companion object {
        fun create(
            context: Context,
            newInfo: PackageInfo?,
            isUpdate: Boolean,
            sizeBytes: Long,
            sourcePackage: String?,
        ): InstallDetails {
            val pm = context.packageManager
            val installed = newInfo?.takeIf { isUpdate }?.let {
                try {
                    pm.getPackageInfo(it.packageName, PackageManager.GET_PERMISSIONS)
                } catch (e: PackageManager.NameNotFoundException) {
                    null
                }
            }
            val permissions = addedPermissions(
                newInfo?.requestedPermissions, installed?.requestedPermissions
            ).mapNotNull {
                try {
                    pm.getPermissionInfo(it, 0)
                        .takeIf { info -> info.protection == PermissionInfo.PROTECTION_DANGEROUS }
                        ?.loadLabel(pm)
                } catch (e: PackageManager.NameNotFoundException) {
                    null
                }
            }.distinct()
            val source = sourcePackage
                ?.takeIf { it != context.packageName }
                ?.let {
                    try {
                        pm.getApplicationInfo(it, 0).loadLabel(pm)
                    } catch (e: PackageManager.NameNotFoundException) {
                        null
                    }
                }
            return InstallDetails(
                newInfo?.versionName, installed?.versionName, sizeBytes, source, permissions
            )
        }

        private fun addedPermissions(
            requested: Array<String>?,
            installed: Array<String>?,
        ): List<String> = requested.orEmpty().toList() - installed.orEmpty().toSet()
    }
}
