package app.finanzas.capture

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import app.finanzas.data.db.KeyEpochDao
import app.finanzas.data.db.KeyEpochEntity
import app.finanzas.security.AppLog
import app.finanzas.security.DiagnosticCode
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class EpochKey(val epoch: Int, val key: SecretKey)

/**
 * Install-scoped HMAC keys in Android Keystore, one per epoch. A missing or unusable key
 * creates a new epoch; an old key is never reused or exported (docs/13 FS-09, KEY-01).
 */
class FingerprintKeys(
    private val dao: KeyEpochDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val aliasPrefix: String = "finanzas_fp_e"
) {
    private val mutex = Mutex()

    suspend fun active(): EpochKey? = mutex.withLock {
        val current = dao.active()
        val key = current?.let { load(it.keystoreAlias) }
        if (current != null && key != null) EpochKey(current.epoch, key) else rotateLocked()
    }

    /** Called when the active key fails at use time. */
    suspend fun rotate(): EpochKey? = mutex.withLock { rotateLocked() }

    private suspend fun rotateLocked(): EpochKey? {
        val epoch = dao.maxEpoch() + 1
        val alias = "$aliasPrefix$epoch"
        val key = try {
            generate(alias)
        } catch (e: GeneralSecurityException) {
            AppLog.error(DiagnosticCode.KEY_UNAVAILABLE)
            return null
        }
        dao.deactivateAll()
        dao.insert(KeyEpochEntity(epoch = epoch, keystoreAlias = alias, active = true, createdAtMs = clock()))
        AppLog.debug(DiagnosticCode.KEY_EPOCH_CREATED)
        return EpochKey(epoch, key)
    }

    private fun load(alias: String): SecretKey? = try {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        store.getKey(alias, null) as? SecretKey
    } catch (e: GeneralSecurityException) {
        null
    } catch (e: IOException) {
        null
    }

    private fun generate(alias: String): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE)
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN).build())
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
    }
}
