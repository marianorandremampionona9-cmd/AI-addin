package mg.madagestion.data

import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import mg.madagestion.core.BusinessException

/**
 * Contrôle et installation d'une sauvegarde (fichier .db créé par « Sauvegarder la base de données »,
 * sur Android comme sur Windows : le schéma est le même).
 */
object BackupService {

    /** Version du schéma lue par cette application (voir @Database dans AppDatabase). */
    const val SUPPORTED_VERSION = 2

    private val REQUIRED_TABLES = listOf("companies", "accounts", "journals", "journal_entries", "entry_lines", "invoices", "payments")

    /** Vrai si l'application a déjà une base (donc n'en est pas à son premier lancement). */
    fun databaseExists(context: Context): Boolean = context.getDatabasePath(AppDatabase.NAME).exists()

    /** Copie le fichier choisi par l'utilisateur dans le cache de l'application. */
    fun copyToCache(context: Context, uri: Uri): File {
        val target = File(context.cacheDir, "restauration.db")
        val input = context.contentResolver.openInputStream(uri)
            ?: throw BusinessException("Impossible de lire le fichier choisi.")
        input.use { i -> target.outputStream().use { o -> i.copyTo(o) } }
        File(target.path + "-wal").delete()
        File(target.path + "-shm").delete()
        return target
    }

    /**
     * Vérifie qu'un fichier est une sauvegarde MadaGestion utilisable.
     * À appeler sur la copie du cache, jamais sur le fichier d'origine.
     * @return null si tout est correct, sinon un message à afficher à l'utilisateur.
     */
    fun check(file: File): String? {
        if (!file.isFile) return "Fichier introuvable."
        try {
            val db = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                val inList = REQUIRED_TABLES.joinToString(",") { "'$it'" }
                val tables = DatabaseUtils.longForQuery(
                    db, "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name IN ($inList)", null
                ).toInt()
                if (tables < REQUIRED_TABLES.size) return "Ce fichier n'est pas une sauvegarde MadaGestion."
                val version = db.version
                if (version > SUPPORTED_VERSION) {
                    return "Cette sauvegarde vient d'une version plus récente de MadaGestion (base v$version). Mettez l'application à jour."
                }
                if (version < SUPPORTED_VERSION) {
                    return "Cette sauvegarde vient d'une ancienne version de MadaGestion (base v$version). " +
                        "Ouvrez-la d'abord dans MadaGestion 0.4.0 ou plus récent, puis refaites une sauvegarde."
                }
                val quick = DatabaseUtils.stringForQuery(db, "PRAGMA quick_check", null)
                if (quick != "ok") return "Ce fichier de sauvegarde est endommagé ($quick)."
            } finally {
                db.close()
            }
            return null
        } catch (e: Exception) {
            return "Ce fichier n'est pas une base MadaGestion lisible."
        } finally {
            File(file.path + "-wal").delete()
            File(file.path + "-shm").delete()
            File(file.path + "-journal").delete()
        }
    }

    /** Remplace la base par [source]. La base ne doit pas être ouverte (voir AppDatabase.closeInstance). */
    fun install(context: Context, source: File) {
        val target = context.getDatabasePath(AppDatabase.NAME)
        target.parentFile?.mkdirs()
        // Copie complète d'abord : si elle échoue, l'ancienne base est encore là.
        val staged = File(target.parentFile, target.name + ".restauration.tmp")
        source.copyTo(staged, overwrite = true)
        File(target.path + "-wal").delete()
        File(target.path + "-shm").delete()
        File(target.path + "-journal").delete()
        if (target.exists() && !target.delete()) {
            staged.delete()
            throw BusinessException("Impossible de remplacer la base actuelle.")
        }
        if (!staged.renameTo(target)) {
            staged.copyTo(target, overwrite = true)
            staged.delete()
        }
    }
}
