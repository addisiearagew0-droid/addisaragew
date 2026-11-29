package com.example.device

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.example.model.CreatorSupportInfo

enum class CreatorPaymentChannel(
    val displayNameAm: String,
    val displayNameEn: String,
    val accountNumber: String,
    val ussdCode: String,
    val knownPackages: List<String>,
    val matchKeywords: List<String>
) {
    TELEBIRR(
        displayNameAm = "ቴሌብር",
        displayNameEn = "Telebirr",
        accountNumber = CreatorSupportInfo.TELEBIRR_NUMBER,
        ussdCode = "*127#",
        knownPackages = listOf(
            "cn.tydic.ethiopay",
            "com.ethiopay.telebirr",
            "et.ethiotel.telebirr"
        ),
        matchKeywords = listOf("telebirr", "ethiopay")
    ),
    CBE(
        displayNameAm = "ሲቢኢ",
        displayNameEn = "CBE",
        accountNumber = CreatorSupportInfo.CBE_ACCOUNT,
        ussdCode = "*889#",
        knownPackages = listOf(
            "com.combanketh.mobilebanking",
            "prod.cbe.birr",
            "com.cbe.mobilebanking"
        ),
        matchKeywords = listOf("cbe", "commercial bank", "combanketh")
    ),
    ABYSSINIA(
        displayNameAm = "አቢሲኒያ ባንክ",
        displayNameEn = "Bank of Abyssinia",
        accountNumber = CreatorSupportInfo.ABYSSINIA_ACCOUNT,
        ussdCode = "*815#",
        knownPackages = listOf(
            "com.boa.boaMobileBanking",
            "com.boa.apollo",
            "com.bankofabyssinia.mobile"
        ),
        matchKeywords = listOf("abyssinia", "apollo", "boa")
    )
}

object CreatorPaymentLauncher {

    fun copyAndOpenPaymentPage(context: Context, channel: CreatorPaymentChannel) {
        copyAccountToClipboard(context, channel.displayNameEn, channel.accountNumber)

        val launchedAppName = launchPaymentAppIfInstalled(context, channel)
        if (launchedAppName != null) {
            Toast.makeText(
                context,
                "${channel.accountNumber} ተቀድቷል • $launchedAppName መክፈያ ገፅ ተከፍቷል (Paste ያድርጉ)",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val openedDialer = openUssdPaymentDialer(context, channel.ussdCode)
        if (openedDialer) {
            Toast.makeText(
                context,
                "${channel.accountNumber} ተቀድቷል • የ${channel.displayNameAm} መክፈያ (${channel.ussdCode}) ተከፍቷል",
                Toast.LENGTH_LONG
            ).show()
        } else {
            Toast.makeText(
                context,
                "${channel.displayNameEn} (${channel.accountNumber}) ተቀድቷል • Copied!",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun copyAccountToClipboard(context: Context, label: String, account: String) {
        runCatching {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText(label, account))
        }
    }

    private fun launchPaymentAppIfInstalled(
        context: Context,
        channel: CreatorPaymentChannel
    ): String? {
        val pm = context.packageManager

        // 1. Try known package IDs directly first
        for (pkg in channel.knownPackages) {
            val launchIntent = pm.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                val started = runCatching {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                }.isSuccess
                if (started) {
                    return channel.displayNameEn
                }
            }
        }

        // 2. Scan installed launcher activities by label or package keyword
        val queryIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(queryIntent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(queryIntent, 0)
            }
        }.getOrDefault(emptyList())

        for (info in resolved) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName) continue
            val label = info.loadLabel(pm).toString().trim()
            val pkgLower = pkg.lowercase()
            val labelLower = label.lowercase()
            val matches = channel.matchKeywords.any { kw ->
                labelLower.contains(kw) || pkgLower.contains(kw)
            }
            if (matches) {
                val launchIntent = pm.getLaunchIntentForPackage(pkg) ?: continue
                val started = runCatching {
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launchIntent)
                }.isSuccess
                if (started) {
                    return label.ifBlank { channel.displayNameEn }
                }
            }
        }

        return null
    }

    private fun openUssdPaymentDialer(context: Context, ussdCode: String): Boolean {
        return runCatching {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(ussdCode)}")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            true
        }.getOrDefault(false)
    }
}
