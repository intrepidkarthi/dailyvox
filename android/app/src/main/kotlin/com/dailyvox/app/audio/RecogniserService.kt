package com.dailyvox.app.audio

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.util.Xml
import org.xmlpull.v1.XmlPullParser

/**
 * The phone side of [VoiceSupport]: which service Android will bind for
 * on-device speech, whether it is installed and on, and how to open the screen
 * that fixes it.
 *
 * Nothing here asks for a permission. The service package is visible to this
 * app through the manifest's <queries> (the RecognitionService intent, plus the
 * two Google speech packages by name, so a DISABLED one -- which no intent
 * resolves to -- can still be told apart from a missing one).
 */
object RecogniserService {

    private const val TAG = "DailyVoxSpeech"

    /**
     * The maker's on-device service, as `createOnDeviceSpeechRecognizer` reads
     * it: `config_defaultOnDeviceSpeechRecognitionService`, a framework string
     * the phone's maker overlays. This is NOT Settings › Voice input -- on a
     * Galaxy that can say Samsung while on-device recognition is Google's.
     */
    @SuppressLint("DiscouragedApi")
    fun configuredComponent(context: Context): ComponentName? = runCatching {
        val id = context.resources.getIdentifier("config_defaultOnDeviceSpeechRecognitionService", "string", "android")
        if (id == 0) null else context.getString(id).trim().takeIf { it.isNotEmpty() }?.let(ComponentName::unflattenFromString)
    }.getOrNull()

    /** The user's default voice input (Settings.Secure), for diagnostics only. */
    fun defaultVoiceInput(context: Context): String? = runCatching {
        android.provider.Settings.Secure.getString(context.contentResolver, "voice_recognition_service")
    }.getOrNull()

    fun state(context: Context, pkg: String?): ServiceState {
        if (pkg == null) return ServiceState.UNKNOWN
        val pm = context.packageManager
        return try {
            val info = pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_DISABLED_COMPONENTS.toLong()))
            val setting = runCatching { pm.getApplicationEnabledSetting(pkg) }.getOrNull()
            val off = !info.enabled ||
                setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
                setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
            if (off) ServiceState.DISABLED else ServiceState.ENABLED
        } catch (_: PackageManager.NameNotFoundException) {
            ServiceState.MISSING
        } catch (_: Throwable) {
            ServiceState.UNKNOWN
        }
    }

    /** Everything [VoiceSupport.assess] needs, from the phone and the probe cache. */
    fun facts(context: Context): RecogniserFacts {
        val available = Build.VERSION.SDK_INT >= 33 && runCatching {
            SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        }.getOrDefault(false)
        val pkg = configuredComponent(context)?.packageName
        val probed = !SpeechCapture.needsProbe(context)
        return RecogniserFacts(
            onDeviceAvailable = available,
            servicePackage = pkg,
            serviceState = state(context, pkg),
            installed = if (probed) SpeechCapture.installedPacks(context) else null,
            supported = SpeechCapture.supportedPacks(context),
        )
    }

    fun status(context: Context): VoiceStatus = VoiceSupport.assess(facts(context), SpeechCapture.wanted(context))

    /** The service app's name as the phone shows it, e.g. "Speech Recognition & Synthesis". */
    fun label(context: Context, pkg: String? = configuredComponent(context)?.packageName): String? = pkg?.let {
        runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(it, PackageManager.ApplicationInfoFlags.of(PackageManager.MATCH_DISABLED_COMPONENTS.toLong()))).toString()
        }.getOrNull()
    }

    /**
     * The service's own settings screen, as it declares it: the `settingsActivity`
     * of its `android.speech` meta-data. It is how Android Settings finds the
     * gear beside a voice-input service, and the screen where Google's service
     * lists its offline languages -- so it is the right first stop for a pack.
     */
    fun settingsActivity(context: Context): ComponentName? = runCatching {
        val component = configuredComponent(context) ?: return null
        val pm = context.packageManager
        val si = pm.queryIntentServices(
            Intent(RecognitionService.SERVICE_INTERFACE).setPackage(component.packageName),
            PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()),
        ).firstOrNull { it.serviceInfo.name == component.className }?.serviceInfo ?: return null
        si.loadXmlMetaData(pm, RecognitionService.SERVICE_META_DATA)?.use { parser ->
            var type = parser.next()
            while (type != XmlPullParser.END_DOCUMENT && type != XmlPullParser.START_TAG) type = parser.next()
            val res = pm.getResourcesForApplication(si.applicationInfo)
            val a = res.obtainAttributes(Xml.asAttributeSet(parser), intArrayOf(android.R.attr.settingsActivity))
            val name = try { a.getString(0) } finally { a.recycle() }
            name?.takeIf { it.isNotBlank() }?.let { ComponentName(si.packageName, it) }
        }
    }.getOrNull()

    private fun intentFor(context: Context, route: FixRoute): Intent? {
        val pkg = configuredComponent(context)?.packageName
        return when (route) {
            FixRoute.SERVICE_SETTINGS -> settingsActivity(context)?.let { Intent(Intent.ACTION_MAIN).setComponent(it) }
            FixRoute.APP_DETAILS -> pkg?.let {
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", it, null))
            }
            // Play does the fetching, in its own process. DailyVox opens a page;
            // it still has no network permission and sends nothing.
            FixRoute.STORE_LISTING -> pkg?.takeIf(VoiceSupport::hasStoreListing)
                ?.let { Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$it")) }
            FixRoute.VOICE_INPUT_SETTINGS -> Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS)
            FixRoute.LANGUAGE_SETTINGS -> Intent(android.provider.Settings.ACTION_LOCALE_SETTINGS)
        }
    }

    /** Open the first of [routes] that this phone has. False when none opened. */
    fun open(context: Context, routes: List<FixRoute>): Boolean = routes.any { route ->
        val intent = intentFor(context, route) ?: return@any false
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { android.util.Log.i(TAG, "fix route $route did not open: ${it.javaClass.simpleName}") }
            .isSuccess
    }
}
