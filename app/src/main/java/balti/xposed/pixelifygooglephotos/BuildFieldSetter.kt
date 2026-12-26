package balti.xposed.pixelifygooglephotos

import java.lang.reflect.Field
import java.lang.reflect.Modifier

/**
 * Safely overwrites static fields used to spoof device properties (e.g. [android.os.Build]).
 *
 * ## Why this exists
 *
 * The original implementation wrote spoofed values with
 * [de.robv.android.xposed.XposedHelpers.setStaticObjectField], which internally calls
 * `setStaticFinalField`. On Android 17 (SDK 37) the legacy Xposed bridge resolves the
 * `static final` field and then writes through a pointer that is no longer valid, so the
 * write faults and the whole process dies with a native SIGSEGV right at app start.
 * That is exactly the crash seen in Google Photos when this module is enabled:
 *
 * ```
 * Fatal signal 11 (SIGSEGV) at XposedHelpers.setStaticFinalField
 *     called from DeviceSpoofer.handleLoadPackage
 * ```
 *
 * The fix is to use the standard [java.lang.reflect.Field] API instead:
 *
 *  1. Look the field up with `getDeclaredField`.
 *  2. Clear the `final` modifier if the runtime refuses to write a final field.
 *  3. Write with `Field.set(null, value)` (the supported reflection path on modern ART).
 *  4. Wrap each write in `try/catch`, so a single hostile/unreachable field can never
 *     take down the host process again.
 *
 * This is the same approach used by other device-spoofing modules (Pixel-Props,
 * PlayIntegrityFix) and works on every Android version from the module's minSdk up.
 */
object BuildFieldSetter {

    /**
     * Set a single static field [fieldName] on [clazz] to [value].
     *
     * @return `true` if the field was written, `false` if it could not be set for any reason.
     *         Never throws, so a caller loop can keep going after a failure.
     */
    fun setStaticField(clazz: Class<*>, fieldName: String, value: Any?): Boolean {
        return try {
            val field = clazz.getDeclaredField(fieldName)
            field.isAccessible = true

            // Clear the `final` modifier if needed. On many Android versions writing a
            // final static field only works after the modifier has been removed.
            try {
                if (Modifier.isFinal(field.modifiers)) {
                    val modifiersField = Field::class.java.getDeclaredField("modifiers")
                    modifiersField.isAccessible = true
                    modifiersField.setInt(field, field.modifiers and Modifier.FINAL.inv())
                }
            } catch (_: Throwable) {
                // Some runtimes expose no `modifiers` field. `Field.set` below may still
                // succeed for a whole range of fields, so ignore this and try anyway.
            }

            field.set(null, value)
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Set every entry of [values] as a static field on [clazz].
     *
     * Each entry is applied independently and failures are swallowed, so one bad field
     * never aborts the rest (which is what previously caused the process to crash).
     *
     * @param onApplied optional callback invoked with the field name only when it was
     *                  successfully written. Used for verbose logging.
     * @return the list of field names that could not be written.
     */
    fun setStaticFields(
        clazz: Class<*>,
        values: Map<String, *>,
        onApplied: ((String) -> Unit)? = null,
    ): List<String> {
        val failed = ArrayList<String>(0)
        for ((name, value) in values) {
            if (setStaticField(clazz, name, value)) {
                onApplied?.invoke(name)
            } else {
                failed.add(name)
            }
        }
        return failed
    }
}
