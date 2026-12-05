package workshop.cozmo.arcade

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
internal fun FaceProfiles(robot: LiveRobot) {
    val registry = robot.familiarFaces ?: return
    val session=(androidx.compose.ui.platform.LocalContext.current.applicationContext as WorkshopApplication).session
    var editing by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("") }
    var stored by remember { mutableStateOf(registry.names) }
    DisposableEffect(registry, editing) {
        registry.enrollmentEnabled = editing
        onDispose { registry.enrollmentEnabled = false }
    }
    OutlinedButton(onClick = { editing = !editing }) { Text(if (editing) "Close face profiles" else "Face profiles") }
    if (editing) {
        Text("With their permission, put one face in Cozmo’s camera. The phone stores a local face profile.")
        CameraPanel(robot)
        OutlinedTextField(name, { name = it.take(24) }, label = { Text("Name") }, singleLine = true,
            modifier = Modifier.fillMaxWidth())
        Button(enabled = name.isNotBlank(), onClick = {
            val old=renaming
            message = if(old!=null) registry.rename(old,name) else registry.enroll(name)
            if(message.startsWith("Saved") || message.startsWith("Renamed")) {
                session.pronounceName(name.trim().take(24))
                renaming=null
            }
            stored = registry.names
        }) { Text(if(renaming!=null) "Rename profile" else "Save face") }
        if (message.isNotBlank()) Text(message)
        for (person in stored) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(person, modifier = Modifier.weight(1f))
            TextButton(onClick = { renaming=person;name=person }) { Text("Rename") }
            TextButton(onClick = { registry.remove(person); stored = registry.names; if(renaming==person) renaming=null }) { Text("Remove") }
        }
    }
}
