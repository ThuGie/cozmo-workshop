package workshop.cozmo.arcade

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun CompanionOverview(session: RobotSession,onConnect: () -> Unit) {
    val connected=session.robot.connected
    Column(verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Text("Life with Cozmo",style=MaterialTheme.typography.headlineLarge,fontWeight=FontWeight.Bold)
        Surface(color=MaterialTheme.colorScheme.surfaceVariant,shape=RoundedCornerShape(16.dp)) {
            Column(Modifier.fillMaxWidth().padding(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                MoodFace(if(connected) session.currentMood else Mood.SLEEPY,Modifier.fillMaxWidth().height(100.dp))
                Text(if(connected) session.activity else "Ready for a little adventure?",
                    style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                if(connected && session.detail.isNotBlank()) Text(session.detail,style=MaterialTheme.typography.bodyMedium)
                if(!connected) {
                    Text("Connect to Cozmo’s Wi-Fi to wake him up and play together.",style=MaterialTheme.typography.bodyMedium)
                    Button(onClick=onConnect) { Text("Connect Cozmo") }
                } else if(session.personalityLine.isNotBlank()) {
                    Text("“${session.personalityLine}”",color=MaterialTheme.colorScheme.primary,
                        style=MaterialTheme.typography.bodyLarge)
                }
            }
        }
        val reduced=session.settings.getBoolean("reduced",false)
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
            NeedLine("Energy",session.needs.energy,MaterialTheme.colorScheme.primary,reduced)
            NeedLine("Play",session.needs.play,MaterialTheme.colorScheme.secondary,reduced)
            NeedLine("Tune Up",session.needs.tune,MaterialTheme.colorScheme.tertiary,reduced)
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.SpaceBetween) {
            Column {
                Text("${session.care.sparks} Sparks",style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.Bold)
                Text("${session.care.tokens} of 3 care tokens",style=MaterialTheme.typography.bodySmall,
                    color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(session.care.boxes>0) FilledTonalButton(onClick=session::openBonusBox) {
                Text("Open gift · ${session.care.boxes}")
            } else Text("Fill his needs to earn a gift",style=MaterialTheme.typography.bodySmall,
                color=MaterialTheme.colorScheme.onSurfaceVariant,modifier=Modifier.widthIn(max=140.dp))
        }
    }
}
@Composable
private fun NeedLine(label: String,value: Float,color: Color,reduced: Boolean) {
    val fraction by animateFloatAsState((value/100).coerceIn(0f,1f),
        animationSpec=if(reduced) snap() else tween(200),label=label)
    Row(Modifier.fillMaxWidth().semantics { contentDescription="$label, ${value.toInt()} percent" },
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(label,Modifier.width(68.dp),style=MaterialTheme.typography.labelLarge)
        LinearProgressIndicator(progress={ fraction },modifier=Modifier.weight(1f).height(7.dp),
            color=color,trackColor=MaterialTheme.colorScheme.surfaceVariant)
        Text("${value.toInt()}%",Modifier.width(40.dp),style=MaterialTheme.typography.labelLarge)
    }
}
@Composable
internal fun ActivityRow(title: String,description: String,enabled: Boolean=true,
    actionLabel: String="Play · 1 Spark",onClick: () -> Unit) {
    Surface(onClick=onClick,enabled=enabled,color=MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(vertical=16.dp,horizontal=12.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Text(title,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                Text(description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(actionLabel,style=MaterialTheme.typography.labelMedium,
                color=if(enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier=Modifier.widthIn(max=72.dp))
        }
    }
    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
}
@Composable
internal fun SongLibrary(session: RobotSession,ready: Boolean) {
    var query by remember { mutableStateOf("") }
    var all by remember { mutableStateOf(false) }
    Text("A little concert, whenever you like.",style=MaterialTheme.typography.bodyMedium)
    OutlinedTextField(query,{ query=it.take(60) },label={ Text("Find a song") },singleLine=true,modifier=Modifier.fillMaxWidth())
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        FilterChip(!all,{ all=false },{ Text("Unlocked") })
        FilterChip(all,{ all=true },{ Text("All 39 songs") })
    }
    if(session.care.sparks==0) Text("Earn Sparks through Freeplay, or open a care gift to sing again.")
    val songs=Song.entries.filter { (all || it.unlockKey in session.care.unlocked) && it.title.contains(query,true) }
    if(songs.isEmpty()) Text("No matching songs. Try another title.")
    songs.forEach { song ->
        val unlocked=song.unlockKey in session.care.unlocked
        ActivityRow(song.title,if(unlocked) "Cozmo sings, with his own moves." else "Discover this song in a care gift.",
            ready && !session.busy && unlocked && session.care.sparks>0,if(unlocked) "Sing · 1 Spark" else "Locked") { session.sing(song) }
    }
}
