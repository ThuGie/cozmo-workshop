package workshop.cozmo.arcade

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
        Text("Spoken language · Spreektaal",style=MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            for((code,label) in listOf("en" to "English","nl" to "Nederlands"))
                FilterChip(selected=session.spokenLanguage==code,onClick={session.chooseLanguage(code)},label={Text(label)})
        }
        Text(if(session.spokenLanguage=="nl") "Voor spraak heeft Android een offline Nederlandse stem nodig."
            else "Speech requires an installed offline English voice.")
        SettingsToggle("Mute Cozmo","Quiet mode for his speaker.",muted,onMute)
        Text("Speaker volume · $volume%",style=MaterialTheme.typography.titleMedium)
        Slider(volume.toFloat(),{ onVolume(it.toInt()) },valueRange=0f..100f,enabled=!muted)
        SettingsToggle("Reduce screen motion","Keeps the app’s animations still. Robot movement is separate.",reduced,onReduced)
        SettingsToggle("Freeplay movement","Let Cozmo explore and play on his own.",session.movement,session::allowFreeplayMovement)
        SettingsToggle("Return home to rest","Uses a remembered dock or a calibrated charger sticker.",session.returnHomeToRest,session::enableReturnHomeToRest)
        HorizontalDivider()
        Text("His own little personality",style=MaterialTheme.typography.titleLarge)
        SettingsToggle("Local personality","Let Cozmo choose what to do and comment on things he sees.",session.personalityEnabled,session::enablePersonality)
        Text(session.personalityStatus,style=MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick=onPersonality) { Text(if(session.companion.installed) "Chat & model settings" else "Set up personality") }
        HorizontalDivider()
        SettingsToggle("Monochrome inspection","Color is recommended for hands, faces and objects. Monochrome gives more horizontal marker detail.",session.robot.sharpCamera,session.robot::useSharpCamera)
        Text("Connection & home",style=MaterialTheme.typography.titleLarge)
        Text(session.home.status)
        Text(session.robot.chargerVisionStatus,style=MaterialTheme.typography.bodySmall)
        var width by remember { mutableStateOf(session.settings.getFloat("charger-marker-width",27f).toString()) }
        var height by remember { mutableStateOf(session.settings.getFloat("charger-marker-height",20f).toString()) }
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(width,{ width=it.take(6) },label={ Text("Sticker width (mm)") },singleLine=true,modifier=Modifier.weight(1f))
            OutlinedTextField(height,{ height=it.take(6) },label={ Text("Height (mm)") },singleLine=true,modifier=Modifier.weight(1f))
        }
        val w=width.toFloatOrNull();val h=height.toFloatOrNull()
        OutlinedButton(enabled=w!=null && h!=null && w in 5f..100f && h in 5f..100f,onClick={
            session.pause("Charger marker size changed")
            session.settings.edit().putFloat("charger-marker-width",w!!).putFloat("charger-marker-height",h!!).apply()
            session.home.forgetStickerCalibration()
        }) { Text("Save sticker size") }
        if(session.home.visuallyCalibrated) OutlinedButton(onClick={
            session.pause("Charger sticker calibration cleared");session.home.forgetStickerCalibration()
        }) { Text("Forget sticker calibration") }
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
