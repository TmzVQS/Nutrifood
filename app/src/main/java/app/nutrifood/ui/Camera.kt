package app.nutrifood.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * Prendre une photo avec l'appareil photo du téléphone, rangée à l'adresse donnée. L'appli déclare l'autorisation caméra (pour le scanner) :
 * Android exige alors qu'elle soit accordée ici aussi, sinon l'appli s'arrête. On la demande donc d'abord.
 */
@Composable
fun rememberCamera(onResult: (Boolean) -> Unit): (Uri) -> Unit {
    val context = LocalContext.current
    var waiting by rememberSaveable { mutableStateOf<String?>(null) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { onResult(it) }
    fun shoot(uri: Uri) {
        try { take.launch(uri) } catch (_: Exception) { Toast.makeText(context, "Aucun appareil photo disponible", Toast.LENGTH_LONG).show(); onResult(false) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val uri = waiting?.let(Uri::parse); waiting = null
        if (ok) uri?.let(::shoot)
        else {
            onResult(false)
            Toast.makeText(context, "Il faut autoriser la caméra pour prendre une photo", Toast.LENGTH_LONG).show()
            // Refusée pour de bon : Android ne pose plus la question, seuls les réglages le permettent
            if (refused && (context as? Activity)?.shouldShowRequestPermissionRationale(Manifest.permission.CAMERA) == false)
                runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))) }
            refused = true
        }
    }
    return { uri ->
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) shoot(uri)
        else { waiting = uri.toString(); ask.launch(Manifest.permission.CAMERA) }
    }
}
