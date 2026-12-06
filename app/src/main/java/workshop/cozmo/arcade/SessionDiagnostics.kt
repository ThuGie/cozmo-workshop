package workshop.cozmo.arcade

import android.content.pm.ApplicationInfo
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SessionDiagnostics(session: RobotSession) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var snapshot by remember { mutableStateOf("") }
    var exportStatus by remember { mutableStateOf("") }
    val robot=session.robot
    fun report(): String=buildString {
        appendLine("Cozmo Workshop diagnostics — ${java.time.Instant.now()}")
        appendLine("App ${context.packageManager.getPackageInfo(context.packageName,0).versionName}; debug=${context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE!=0}")
        appendLine("Connection: ${robot.status}; telemetry fresh=${robot.telemetryFresh}")
        appendLine("Activity: ${session.activity}; detail=${session.detail}; wake=${session.wakeStage}")
        appendLine("Decision: ${session.behaviorReason}")
        appendLine("Camera: ${robot.cameraSourceSize}; packets=${robot.cameraPackets}; decoded=${robot.decodedCameraFrames}; pose matched=${robot.cameraPoseMatched}; age=${SystemClock.elapsedRealtime()-robot.cameraImageAt} ms")
        appendLine("Camera decode socket-loop time: ${robot.lastCameraDecodeMs} ms; head target=${robot.lastHeadTarget}")
        appendLine("Camera readiness: ${robot.cameraReadiness}; recovery=${robot.cameraRecovery}")
        appendLine("Camera pose: ${robot.cameraPoseStatus}; robot clock=${robot.robotClock}; image clock=${robot.cameraClock}")
        appendLine("Navigation: ${robot.visionStatus}; ready=${robot.detection.navigationReady}")
        appendLine("Camera exposure: ${robot.cameraExposureStatus}")
        appendLine("Objects: ${robot.objectVisionStatus}")
        appendLine("Depth: ${robot.depthVisionStatus}")
        appendLine("IMU: ${session.imuStatus}")
        appendLine("Hands: ${robot.handVisionStatus}; fresh=${robot.detection.handsFresh}; detections=${robot.detection.hands.size}")
        appendLine("Faces: fresh=${robot.detection.facesFresh}; count=${robot.detection.faces}")
        appendLine("Cubes: radio=${robot.cubeIds.size}; tracked=${robot.cubeVision?.poses?.size ?: 0}; ${robot.cubeVision?.status}")
        appendLine("Home: ${session.home.status}; ${robot.chargerVisionStatus}")
        robot.cameraCalibration?.let { appendLine("Camera calibration: ${it.width}x${it.height}; fx=${it.fx}; fy=${it.fy}; cx=${it.cx}; cy=${it.cy}; distortion=${it.distortion}") }
        robot.telemetry?.let {
            appendLine("Motion: head=${it.headAngle} rad; lift=${it.liftHeight} mm; wheels=${it.leftWheel}/${it.rightWheel} mm/s; pitch=${it.pitch} rad")
            appendLine("Edge sensors raw: ${it.cliffRaw}; touch=${it.touch}")
            appendLine("Local map: generation=${session.navigationWorld.generation}; observed forward runway=${session.navigationWorld.runway(it,SystemClock.elapsedRealtime())} mm")
        }
        appendLine("Speaker transport: sent=${robot.audioFramesSent}; consumed=${robot.audioFramesPlayed}")
        appendLine("Personality: installed=${session.companion.installed}; loaded=${session.companion.ready}; ${session.personalityStatus}")
        robot.telemetry?.let { appendLine("Sensors: voltage=${it.voltage}; pickedUp=${it.pickedUp}; cliff=${it.cliff}; falling=${it.falling}; contacts=${it.onCharger}; charging=${it.charging}; poseFrame=${it.poseFrame}/${it.poseOrigin}") }
        appendLine();appendLine("Recent activity trace")
        session.traces.asReversed().forEach { appendLine(it) }
    }
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if(uri!=null) scope.launch {
            exportStatus=try {
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(snapshot) } ?: error("Cannot open destination") }
                "Diagnostics saved"
            } catch(_: Exception) { "Could not save diagnostics. Choose another location." }
        }
    }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("Current robot health",style=MaterialTheme.typography.titleMedium)
        Text("Camera: ${robot.cameraSourceSize} · ${if(robot.cameraFresh) "live" else "stale or missing"}")
        Text("Frame position: ${if(robot.cameraPoseMatched) "matched to robot state" else "not matched — navigation held"}")
        Text("Hands: ${robot.handVisionStatus}")
        Text("Faces: ${if(robot.detection.facesFresh) robot.detection.faces.toString() else "waiting for fresh result"}")
        Text("Cubes: ${robot.cubeIds.size} connected · ${robot.cubeVision?.poses?.size ?: 0} tracked")
        Text("Floor: ${if(robot.detection.navigationReady) "navigation calibrated" else "waiting for calibrated view"}")
        Text("Home: ${session.home.status}")
        Text("Pose timing: ${robot.cameraPoseStatus}")
        Text(session.liftStatus)
        Text(session.behaviorReason,style=MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick={ snapshot=report();save.launch("cozmo-diagnostics.txt") }) { Text("Save diagnostics") }
        if(exportStatus.isNotBlank()) Text(exportStatus)
        HorizontalDivider()
        session.traces.take(18).forEach { Text(it,style=MaterialTheme.typography.bodySmall) }
    }
}
