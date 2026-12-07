package workshop.cozmo.arcade

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale

@Composable
internal fun PersonalitySetup(local: LocalCompanion,enabled: Boolean,onImport: ()->Unit) {
    val context=LocalContext.current
    val download=local.download
    val state=download.state
    var mobile by remember { mutableStateOf(false) }
    fun amount(bytes: Long)=if(bytes<1_000_000_000L) String.format(Locale.getDefault(),"%.1f MB",bytes/1_000_000.0) else String.format(Locale.getDefault(),"%.2f GB",bytes/1_000_000_000.0)
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        VoiceSetup()
        Text("Set up his personality",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
        Text("Download the model once. Cozmo can then make his own playful comments without internet.")
        Text("${PersonalityDownload.NAME} · ${amount(PersonalityDownload.SIZE)} · Apache 2.0",style=MaterialTheme.typography.bodyMedium)
        Text("Use your normal internet Wi-Fi for setup; Cozmo’s Wi-Fi has no internet. Allow 3.3 GB of free storage. A phone with 6 GB RAM or more is recommended.",style=MaterialTheme.typography.bodySmall)
        if(local.installed && state.phase !in setOf(DownloadPhase.READY,DownloadPhase.VERIFYING)) {
            Text("A model is already installed. It is kept until its replacement passes the checks.",style=MaterialTheme.typography.bodySmall)
        }
        Text(state.message,color=if(state.phase==DownloadPhase.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        when(state.phase) {
            DownloadPhase.DOWNLOADING,DownloadPhase.WAITING -> {
                val fraction=(state.bytes.toFloat()/state.total.coerceAtLeast(1)).coerceIn(0f,1f)
                LinearProgressIndicator(progress={ fraction },modifier=Modifier.fillMaxWidth())
                Text("${String.format(Locale.getDefault(), "%.1f", fraction*100)}% · ${amount(state.bytes)} / ${amount(state.total)}",style=MaterialTheme.typography.bodySmall)
            }
            DownloadPhase.VERIFYING,DownloadPhase.CANCELLING -> LinearProgressIndicator(Modifier.fillMaxWidth())
            else -> Unit
        }
        if(!state.active) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Checkbox(checked=mobile,onCheckedChange={ mobile=it },enabled=enabled)
                Text("Allow mobile data for this download",Modifier.weight(1f),style=MaterialTheme.typography.bodyMedium)
            }
            Button(enabled=enabled,onClick={ download.start(mobile) },modifier=Modifier.fillMaxWidth().heightIn(min=52.dp)) {
                Text(when(state.phase) {
                    DownloadPhase.FAILED,DownloadPhase.CANCELLED->"Retry download"
                    else->if(local.installed) "Download a replacement model" else "Download personality model"
                })
            }
        } else if(state.phase in setOf(DownloadPhase.WAITING,DownloadPhase.DOWNLOADING)) {
            OutlinedButton(onClick=download::cancel,modifier=Modifier.heightIn(min=48.dp)) { Text("Cancel download") }
        }
        if(!state.active) TextButton(enabled=enabled,onClick=onImport) { Text("Choose a model file instead") }
        TextButton(onClick={ context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(PersonalityDownload.SOURCE))) }) {
            Text("Model source and license")
        }
        Text("Freeplay works without this model. Spoken comments also need an offline voice installed on your phone.",style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick={
            val intent=Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
            if(intent.resolveActivity(context.packageManager)!=null) context.startActivity(intent)
            else context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS))
        },modifier=Modifier.heightIn(min=48.dp)) { Text("Set up an offline speaking voice") }
        HorizontalDivider()
    }
}
