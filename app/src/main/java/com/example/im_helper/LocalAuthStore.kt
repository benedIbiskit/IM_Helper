package io.github.benedibiskit.imhelper

import android.content.Context
import android.util.Base64
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

internal const val REGISTRATION_PREFERENCES = "local_registration"

internal data class ProfileDetails(
    val patientId: String = "",
    val emergencyName: String = "",
    val emergencyRelation: String = "",
    val emergencyPhone: String = "",
    val diagnosis: String = "",
    val allergies: String = "",
    val chronicConditions: String = "",
    val height: String = "",
    val weight: String = "",
    val insuranceTitle: String = "",
    val insurancePolicy: String = "",
    val insuranceStatus: String = ""
)

internal class LocalAuthStore(context: Context) {

    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        REGISTRATION_PREFERENCES,
        Context.MODE_PRIVATE
    )

    enum class RegistrationResult {
        STARTED,
        ACCOUNT_ALREADY_EXISTS
    }

    enum class LoginResult {
        SUCCESS,
        ACCOUNT_NOT_FOUND,
        INVALID_CREDENTIALS
    }

    fun beginRegistration(
        name: String,
        email: String,
        phone: String,
        password: String
    ): RegistrationResult {
        if (isRegistered()) return RegistrationResult.ACCOUNT_ALREADY_EXISTS

        val salt = ByteArray(SALT_SIZE)
        SecureRandom().nextBytes(salt)
        val passwordHash = derivePasswordHash(password, salt)
        val editor = preferences.edit()
            .putString(KEY_EMAIL, normalizeEmail(email))
            .putString(KEY_PASSWORD_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PASSWORD_HASH, Base64.encodeToString(passwordHash, Base64.NO_WRAP))
            .putString(KEY_FULL_NAME, name.trim())
            .putString(KEY_PHONE, phone.trim())
            .putBoolean(KEY_REGISTERED, false)
            .putBoolean(KEY_AUTHENTICATED, false)

        check(editor.commit()) { "Unable to save pending registration." }
        return RegistrationResult.STARTED
    }

    fun completeRegistration(
        birthYear: Int,
        gender: String,
        bloodType: String
    ) {
        check(
            preferences.contains(KEY_PASSWORD_SALT) &&
                preferences.contains(KEY_PASSWORD_HASH) &&
                preferences.contains(KEY_EMAIL)
        ) { "Cannot complete registration without saved credentials." }

        MedicineStore(appContext).clearAll()
        val appointments = appContext.getSharedPreferences(
            APPOINTMENTS_PREFERENCES,
            Context.MODE_PRIVATE
        )
        check(appointments.edit().remove(APPOINTMENTS_KEY).commit()) {
            "Unable to clear saved appointments."
        }
        MetricHistoryStore(appContext).clearAll()
        WaterIntakeStore(appContext).clearAll()
        StepCounterHistory(appContext).clearAll()

        val editor = preferences.edit()
            .putInt(KEY_BIRTH_YEAR, birthYear)
            .putString(KEY_GENDER, gender)
            .putString(KEY_BLOOD_TYPE, bloodType)
            .putBoolean(KEY_REGISTERED, true)
            .putBoolean(KEY_AUTHENTICATED, true)
        check(editor.commit()) { "Unable to complete registration." }
    }

    fun authenticate(email: String, password: String): LoginResult {
        if (!isRegistered()) return LoginResult.ACCOUNT_NOT_FOUND

        val storedEmail = preferences.getString(KEY_EMAIL, null)
        val encodedSalt = preferences.getString(KEY_PASSWORD_SALT, null)
        val encodedHash = preferences.getString(KEY_PASSWORD_HASH, null)
            ?: return LoginResult.ACCOUNT_NOT_FOUND
        if (storedEmail == null || encodedSalt == null) return LoginResult.ACCOUNT_NOT_FOUND
        if (normalizeEmail(email) != storedEmail) return LoginResult.INVALID_CREDENTIALS

        val salt = Base64.decode(encodedSalt, Base64.NO_WRAP)
        val expectedHash = Base64.decode(encodedHash, Base64.NO_WRAP)
        val actualHash = derivePasswordHash(password, salt)
        if (!MessageDigest.isEqual(expectedHash, actualHash)) {
            return LoginResult.INVALID_CREDENTIALS
        }

        val editor = preferences.edit().putBoolean(KEY_AUTHENTICATED, true)
        check(editor.commit()) { "Unable to save authenticated session." }
        return LoginResult.SUCCESS
    }

    fun isRegistered(): Boolean = preferences.getBoolean(KEY_REGISTERED, false)

    fun isAuthenticated(): Boolean =
        isRegistered() && preferences.getBoolean(KEY_AUTHENTICATED, false)

    fun logout() {
        val editor = preferences.edit().putBoolean(KEY_AUTHENTICATED, false)
        check(editor.commit()) { "Unable to clear authenticated session." }
    }

    fun fullName(): String =
        preferences.getString(KEY_FULL_NAME, null).orEmpty()

    fun email(): String = preferences.getString(KEY_EMAIL, null).orEmpty()

    fun phone(): String = preferences.getString(KEY_PHONE, null).orEmpty()

    fun gender(): String = preferences.getString(KEY_GENDER, null).orEmpty()

    fun bloodType(): String =
        preferences.getString(KEY_BLOOD_TYPE, null).orEmpty()

    fun updateProfile(
        name: String,
        email: String,
        phone: String,
        birthYear: Int,
        gender: String,
        bloodType: String,
        details: ProfileDetails
    ) {
        check(isRegistered()) { "Cannot update a profile before registration." }
        val editor = preferences.edit()
            .putString(KEY_FULL_NAME, name.trim())
            .putString(KEY_EMAIL, normalizeEmail(email))
            .putString(KEY_PHONE, phone.trim())
            .putInt(KEY_BIRTH_YEAR, birthYear)
            .putString(KEY_GENDER, gender)
            .putString(KEY_BLOOD_TYPE, bloodType)
            .putString(KEY_PATIENT_ID, details.patientId.trim())
            .putString(KEY_EMERGENCY_NAME, details.emergencyName.trim())
            .putString(KEY_EMERGENCY_RELATION, details.emergencyRelation.trim())
            .putString(KEY_EMERGENCY_PHONE, details.emergencyPhone.trim())
            .putString(KEY_DIAGNOSIS, details.diagnosis.trim())
            .putString(KEY_ALLERGIES, details.allergies.trim())
            .putString(KEY_CHRONIC_CONDITIONS, details.chronicConditions.trim())
            .putString(KEY_HEIGHT, details.height.trim())
            .putString(KEY_WEIGHT, details.weight.trim())
            .putString(KEY_INSURANCE_TITLE, details.insuranceTitle.trim())
            .putString(KEY_INSURANCE_POLICY, details.insurancePolicy.trim())
            .putString(KEY_INSURANCE_STATUS, details.insuranceStatus.trim())
        check(editor.commit()) { "Unable to update profile data." }
    }

    fun profileDetails(): ProfileDetails = ProfileDetails(
        patientId = preferences.getString(KEY_PATIENT_ID, null).orEmpty(),
        emergencyName = preferences.getString(KEY_EMERGENCY_NAME, null).orEmpty(),
        emergencyRelation = preferences.getString(KEY_EMERGENCY_RELATION, null).orEmpty(),
        emergencyPhone = preferences.getString(KEY_EMERGENCY_PHONE, null).orEmpty(),
        diagnosis = preferences.getString(KEY_DIAGNOSIS, null).orEmpty(),
        allergies = preferences.getString(KEY_ALLERGIES, null).orEmpty(),
        chronicConditions = preferences.getString(KEY_CHRONIC_CONDITIONS, null).orEmpty(),
        height = preferences.getString(KEY_HEIGHT, null).orEmpty(),
        weight = preferences.getString(KEY_WEIGHT, null).orEmpty(),
        insuranceTitle = preferences.getString(KEY_INSURANCE_TITLE, null).orEmpty(),
        insurancePolicy = preferences.getString(KEY_INSURANCE_POLICY, null).orEmpty(),
        insuranceStatus = preferences.getString(KEY_INSURANCE_STATUS, null).orEmpty()
    )

    fun birthYear(): Int? =
        if (preferences.contains(KEY_BIRTH_YEAR)) {
            preferences.getInt(KEY_BIRTH_YEAR, 0)
        } else {
            null
        }

    private fun normalizeEmail(email: String): String = email.trim().lowercase()

    private fun derivePasswordHash(password: String, salt: ByteArray): ByteArray {
        val passwordBytes = password.toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance(HMAC_ALGORITHM)
        mac.init(SecretKeySpec(passwordBytes, HMAC_ALGORITHM))
        passwordBytes.fill(0)

        val blockIndex = ByteBuffer.allocate(salt.size + Int.SIZE_BYTES)
            .put(salt)
            .putInt(1)
            .array()
        var current = mac.doFinal(blockIndex)
        val result = current.copyOf()

        repeat(PBKDF2_ITERATIONS - 1) {
            current = mac.doFinal(current)
            for (index in result.indices) {
                result[index] = (result[index].toInt() xor current[index].toInt()).toByte()
            }
        }
        current.fill(0)
        return result
    }

    private companion object {
        const val KEY_EMAIL = "auth_email"
        const val KEY_PASSWORD_SALT = "auth_password_salt"
        const val KEY_PASSWORD_HASH = "auth_password_hash"
        const val KEY_REGISTERED = "auth_registered"
        const val KEY_AUTHENTICATED = "auth_authenticated"
        const val KEY_FULL_NAME = "full_name"
        const val KEY_PHONE = "phone"
        const val KEY_BIRTH_YEAR = "birth_year"
        const val KEY_GENDER = "gender"
        const val KEY_BLOOD_TYPE = "blood_type"
        const val KEY_PATIENT_ID = "profile_patient_id"
        const val KEY_EMERGENCY_NAME = "profile_emergency_name"
        const val KEY_EMERGENCY_RELATION = "profile_emergency_relation"
        const val KEY_EMERGENCY_PHONE = "profile_emergency_phone"
        const val KEY_DIAGNOSIS = "profile_diagnosis"
        const val KEY_ALLERGIES = "profile_allergies"
        const val KEY_CHRONIC_CONDITIONS = "profile_chronic_conditions"
        const val KEY_HEIGHT = "profile_height"
        const val KEY_WEIGHT = "profile_weight"
        const val KEY_INSURANCE_TITLE = "profile_insurance_title"
        const val KEY_INSURANCE_POLICY = "profile_insurance_policy"
        const val KEY_INSURANCE_STATUS = "profile_insurance_status"
        const val SALT_SIZE = 16
        const val PBKDF2_ITERATIONS = 120_000
        const val HMAC_ALGORITHM = "HmacSHA256"
    }
}

internal const val APPOINTMENTS_PREFERENCES = "appointments"
internal const val APPOINTMENTS_KEY = "created_appointments"
