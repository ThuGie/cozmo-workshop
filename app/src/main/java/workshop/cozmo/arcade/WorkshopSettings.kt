package workshop.cozmo.arcade

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun WorkshopSettings(session: RobotSession,muted: Boolean,onMute: (Boolean)->Unit,
    reduced: Boolean,onReduced: (Boolean)->Unit,volume: Int,onVolume: (Int)->Unit,
    onPersonality: ()->Unit,onClose: ()->Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical=12.dp),
        verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Text("Make yourself at home",style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
        Text("Sound & movement",style=MaterialTheme.typography.titleLarge)
        SettingsToggle("Mute Cozmo","Quiet mode for his speaker.",muted,onMute)
        Text("Speaker volume · $volume%",style=MaterialTheme.typography.titleMedium)
        Slider(volume.toFloat(),{ onVolume(it.toInt()) },valueRange=0f..100f,enabled=!muted)
        SettingsToggle("Reduce screen motion","Keeps the app’s animations still. Robot movement is separate.",reduced,onReduced)
        SettingsToggle("Freeplay movement","Let Cozmo explore and play on his own.",session.movement,session::allowFreeplayMovement)
        SettingsToggle("Return home to rest","Uses the charger remembered in this session.",session.returnHomeToRest,session::enableReturnHomeToRest)
        HorizontalDivider()
        Text("His own little personality",style=MaterialTheme.typography.titleLarge)
        SettingsToggle("Spontaneous comments","On-device AI reacts to what he sees and chooses to do.",session.personalityEnabled,session::enablePersonality)
        Text(session.personalityStatus,style=MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick=onPersonality) { Text(if(session.companion.installed) "Chat & model settings" else "Import a personality model") }
        HorizontalDivider()
        Text("Connection & home",style=MaterialTheme.typography.titleLarge)
        Text(session.home.status)
        if(session.home.anchor!=null) OutlinedButton(onClick={
            session.pause("Home position cleared")
            session.home.invalidate("home forgotten")
        }) { Text("Forget charger position") }
        if(session.robot.connected) {
            Text("${session.robot.cubeIds.size} cubes connected")
            OutlinedButton(onClick=session.robot::discoverCubes) { Text("Find nearby cubes") }
        }
        OutlinedButton(onClick=onClose,modifier=Modifier.fillMaxWidth()) { Text("Disconnect and close app") }
    }
}
@Composable
private fun SettingsToggle(title: String,description: String,value: Boolean,onChange: (Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(title,style=MaterialTheme.typography.titleMedium)
            Text(description,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(value,onChange)
    }
}
