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
    var editing by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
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
            message = registry.enroll(name)
            stored = registry.names
        }) { Text("Save face") }
        if (message.isNotBlank()) Text(message)
        for (person in stored) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(person, modifier = Modifier.weight(1f))
            TextButton(onClick = { registry.remove(person); stored = registry.names }) { Text("Remove") }
        }
    }
}
