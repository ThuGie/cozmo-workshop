package workshop.cozmo.arcade

import android.graphics.Bitmap
import android.content.Context
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import android.media.FaceDetector
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException

internal enum class PetKind { CAT,DOG }
internal data class PetObservation(val kind: PetKind,val confidence: Float,val at: Long)
internal data class Detection(val faces: Int=0,val markers: Set<Int> = emptySet(),val tower: List<Int> = emptyList(),
    val familiar: List<String> = emptyList(),val measuredAt: Long=0L,val tracks: List<FaceTrack> = emptyList(),
    val abruptChange: Boolean=false,val hands: List<HandObservation> = emptyList(),
    val nearbyMotion: MotionObservation?=null,val obstacles: List<VisualObstacle> = emptyList(),
    val navigationReady: Boolean=false,val facesFresh: Boolean=false,val handsFresh: Boolean=false,
    val ground: List<GroundRegion> = emptyList(),val faceAt: Long=0L,val objects: List<SeenObject> = emptyList(),val depth: DepthObservation?=null) {
    val fresh get()=measuredAt>0 && SystemClock.elapsedRealtime()-measuredAt in 0..650
}

/** Independent bounded workers: slow neural inference never holds navigation data. */
internal class FastVision(private val scope: CoroutineScope,context: Context?) {
    private val stock=context?.let(::StockMarkers)
    private val hands=context?.let(::HandVision)
    private val objects=context?.let(::ObjectVision)
    val objectStatus get()=objects?.status ?: "No object detector"
    private var objectJob: Job?=null
    private var objectStarted=0L
    private var objectBatch=emptyList<SeenObject>()
    private var previousObjects=emptyList<SeenObject>()
    val handStatus get()=hands?.status ?: "No hand detector"
    val cubes=context?.let(::CubeVision)
    val charger=context?.let(::ChargerVision)
    val people=context?.let(::FamiliarFaces)
    @Volatile var carriedCubeId: Int?=null
    @Volatile var cameraMoving=false
    @Volatile var headAngle=0f
    @Volatile var calibration: CameraCalibration?=null
    @Volatile var idsByType: Map<Int,Int> = emptyMap()
    private val motion=MotionMonitor()
    private val markerFlow=MarkerFlow()
    private val depth=context?.let(::DepthVision)
    val depthStatus get()=depth?.status ?: "No depth model"
    private var depthJob: Job?=null
    private var depthStarted=0L
    private var depthBatch: DepthObservation?=null
    private val progress=VisualProgress()
    private val lightDetector=LightSpotVision()
    @Volatile var lightTracking=false
    @Volatile private var lightSpot: LightSpot?=null
    val spot get()=lightSpot?.takeIf { SystemClock.elapsedRealtime()-it.at in 0..500 }
    private val obstacles=ObstacleVision()
    val odometryDisagreementAt get()=progress.disagreementAt
    private val lock=Any()
    @Volatile private var generation=0L
    @Volatile private var closed=false
    private var geometryJob: Job?=null
    private var handJob: Job?=null
    private var faceJob: Job?=null
    private var geometryAt=0L
    private var markerTraceAt=0L
    private var handStarted=0L
    private var faceStarted=0L
    private var lastHead=0f
    private var headSettledSince=0L
    private var fast=Detection()
    private data class Faces(val count: Int=0,val tracks: List<FaceTrack> = emptyList(),val names: List<String> = emptyList(),val at: Long=0)
    private var faceBatch=Faces()
    private var handBatch=emptyList<HandObservation>()
    private var handAt=0L
    private var courseMarkers=emptySet<Int>()
    private var courseTower=emptyList<Int>()
    private var courseAt=0L
    private var geometryStatus="Waiting for camera"
    private val labeler=context?.let { lazy { ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(.65f).build()) } }
    private var labelTime=0L
    @Volatile private var labelling=false
    private var labelledAt=0L
    private val broadSceneLabels=setOf("room","home","indoor","outdoor","fun","leisure","event","interaction",
        "space","pattern","product","object","material","design","furniture","table","floor","wall")
    private var previousLabels=emptySet<String>()
    private var groundedLabels=emptyList<String>()
    private var petCandidate: PetObservation?=null
    private var confirmedPet: PetObservation?=null
    val freshLabels get()=synchronized(lock) { groundedLabels.takeIf { SystemClock.elapsedRealtime()-labelledAt in 0..2500 }.orEmpty() }
    val pet get()=synchronized(lock) { confirmedPet?.takeIf { SystemClock.elapsedRealtime()-it.at in 0..2500 } }
    var labels by mutableStateOf<List<String>>(emptyList());private set
    var status by mutableStateOf("Waiting for camera");private set
    var result by mutableStateOf(Detection());private set

    private fun publish() {
        // Called with lock held. Preserve acquisition times, never completion times.
        val now=SystemClock.elapsedRealtime()
        val faceFresh=faceBatch.at>0 && now-faceBatch.at in 0..1000
        val handFresh=hands?.available==true && handAt>0 && now-handAt in 0..650
        result=fast.copy(depth=depthBatch?.takeIf { now-it.at in 0..650 },objects=objectBatch.filter { now-it.at in 0..1000 },faces=if(faceFresh) faceBatch.count else 0,
            tracks=if(faceFresh) faceBatch.tracks else emptyList(),familiar=if(faceFresh) faceBatch.names else emptyList(),
            hands=if(handFresh) handBatch else emptyList(),facesFresh=faceFresh,handsFresh=handFresh,faceAt=faceBatch.at,
            markers=if(now-courseAt in 0..1000) courseMarkers else emptySet(),
            tower=if(now-courseAt in 0..1000) courseTower else emptyList())
        status=geometryStatus
    }
    fun offer(bitmap: Bitmap,observer: CameraRobotPose?=null,capturedAt: Long=SystemClock.elapsedRealtime()) {
        if(closed) return
        val received=SystemClock.elapsedRealtime()
        val at=capturedAt
        if(received-at !in 0..650) return
        val token=generation
        val moving=cameraMoving
        val head=headAngle
        val intrinsics=calibration
        val identities=idsByType.toMap()
        val carried=carriedCubeId
        if(geometryJob?.isCompleted!=false && received-geometryAt>=80) {
            geometryAt=received
            geometryJob=scope.launch {
                try {
                    if(kotlin.math.abs(head-lastHead)>.008f) headSettledSince=received
                    val stationary=!moving && received-headSettledSince>500
                    lastHead=head
                    motion.offer(bitmap,stationary,at)
                    progress.offer(bitmap,observer,moving,at)
                    val spot=if(lightTracking) lightDetector.scan(bitmap,at) else null
                    val panels=runCatching { markerFlow.extend(bitmap,MarkerGeometry.candidates(bitmap).map { it.copy(match=stock?.match(it.probes)) },at) }
                    val cubeResult=panels.mapCatching { cubes?.scan(bitmap,intrinsics,identities,at,observer,it) }
                    if(cubeResult.isFailure) cubes?.invalidate()
                    if(SystemClock.elapsedRealtime()-markerTraceAt>2000) {
                        markerTraceAt=SystemClock.elapsedRealtime()
                        android.util.Log.i("CozmoVision","${cubes?.status}; camera pose=${observer!=null}; geometry age=${SystemClock.elapsedRealtime()-at} ms; depth=${depthStatus}")
                    }
                    val obstacleResult=runCatching { obstacles.scan(bitmap,intrinsics,observer,at,listOfNotNull(carried?.let { cubes?.identifiedMarkers?.get(it) }?.takeIf { it.at==at })) }
                    panels.mapCatching { charger?.scan(bitmap,intrinsics,observer,at,it) }.onFailure { charger?.clear() }
                    cubes?.excludeCharger(charger?.observation,bitmap.width,bitmap.height)
                    synchronized(lock) {
                        if(token==generation && !closed) {
                            lightSpot=spot
                            val usable=obstacleResult.isSuccess && obstacles.available
                            fast=Detection(measuredAt=at,abruptChange=motion.abruptChange,nearbyMotion=motion.nearby,
                                obstacles=obstacleResult.getOrDefault(emptyList()),navigationReady=usable,ground=obstacles.ground)
                            geometryStatus=when {
                                obstacleResult.isFailure->"Obstacle vision failed: ${obstacleResult.exceptionOrNull()?.javaClass?.simpleName}"
                                !usable->"Camera live · waiting for navigation calibration"
                                cubeResult.isFailure->"Navigation ready · cube vision failed: ${cubeResult.exceptionOrNull()?.javaClass?.simpleName}"
                                else->"Vision ready"
                            }
                            publish()
                        }
                    }
                } catch(cancelled: CancellationException) { throw cancelled }
                catch(failure: Exception) { geometryFailure(token,"${failure.javaClass.simpleName}: ${failure.message.orEmpty().take(160)}") }
                catch(failure: LinkageError) { geometryFailure(token,"${failure.javaClass.simpleName}: ${failure.message.orEmpty().take(160)}") }
            }
        }
        if(depthJob?.isCompleted!=false && received-depthStarted>=400) {
            depthStarted=received
            val cubePoses=cubes?.poses.orEmpty();val cubeMarkers=cubes?.identifiedMarkers.orEmpty()
            val metric=obstacles.depthAnchors
            depthJob=scope.launch {
                val found=depth?.scan(bitmap,at,observer,intrinsics,cubePoses,cubeMarkers,metric)
                synchronized(lock) { if(token==generation && !closed) { depthBatch=found;publish() } }
            }
        }
        if(objectJob?.isCompleted!=false && received-objectStarted>=500) {
            objectStarted=received
            objectJob=scope.launch {
                val found=objects?.scan(bitmap,at).orEmpty()
                synchronized(lock) {
                    if(token==generation && !closed) {
                        objectBatch=found.filter { item ->
                            if(item.label!="person") item.confidence>=.65f || previousObjects.any { previous ->
                                previous.label==item.label && at-previous.at in 1..1600 &&
                                    minOf(item.right,previous.right)>maxOf(item.left,previous.left) &&
                                    minOf(item.bottom,previous.bottom)>maxOf(item.top,previous.top)
                            }
                            else item.confidence>=.75f && faceBatch.at>0 && at-faceBatch.at in -500..700 && faceBatch.tracks.any { face ->
                                face.x in item.left..item.right && face.y in item.top..(item.top+(item.bottom-item.top)*.65f)
                            } && handBatch.none { hand ->
                                at-hand.at in -300..650 && hand.x in item.left..item.right && hand.y in item.top..item.bottom &&
                                    (item.right-item.left)*(item.bottom-item.top)<hand.span*hand.span*2
                            }
                        }
                        previousObjects=found
                        val animal=found.firstOrNull { it.confidence>=.65f && it.label.lowercase() in setOf("cat","dog") }
                        if(animal!=null) {
                            val current=PetObservation(if(animal.label.equals("cat",true)) PetKind.CAT else PetKind.DOG,animal.confidence,at)
                            val previous=petCandidate
                            if(previous?.kind==current.kind && at-previous.at in 250..2000) confirmedPet=current
                            petCandidate=current
                        }
                        publish()
                    }
                }
            }
        }
        if(handJob?.isCompleted!=false && received-handStarted>=150) {
            handStarted=received
            handJob=scope.launch {
                val found=hands?.scan(bitmap,at).orEmpty()
                synchronized(lock) {
                    if(token==generation && !closed) { handBatch=found;handAt=at;publish() }
                }
            }
        }
        if(faceJob?.isCompleted!=false && received-faceStarted>=300) {
            faceStarted=received
            faceJob=scope.launch {
                try {
                    val recognized=people?.scan(bitmap,at)
                    val faces=recognized?.let { Faces(it.count,it.tracks,it.names,at) } ?: if(people==null) scanFaces(bitmap,at) else Faces(at=at)
                    val pixels=IntArray(bitmap.width*bitmap.height)
                    bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
                    val decoded=runCatching { com.google.zxing.multi.qrcode.QRCodeMultiReader().decodeMultiple(
                        BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width,bitmap.height,pixels)))) }.getOrNull()
                    val positioned=decoded.orEmpty().mapNotNull { item ->
                        val id=if(item.text.startsWith("COZMO:")) item.text.substringAfter(':').toIntOrNull() else null
                        if(id==null || id !in 0..6 || item.resultPoints.isNullOrEmpty()) null else id to item.resultPoints.map { it.y }.average()
                    }
                    synchronized(lock) {
                        if(token==generation && !closed) {
                            faceBatch=faces;courseMarkers=positioned.map { it.first }.toSet()
                            courseTower=positioned.filter { it.first in 1..3 }.sortedByDescending { it.second }.map { it.first-1 }
                            courseAt=at;publish()
                        }
                    }
                    label(bitmap,at,token)
                } catch(cancelled: CancellationException) { throw cancelled }
                catch(failure: Exception) { android.util.Log.w("CozmoVision","Face processing failed",failure) }
                catch(failure: LinkageError) { android.util.Log.w("CozmoVision","Face library unavailable",failure) }
            }
        }
    }
    private fun scanFaces(bitmap: Bitmap,at: Long): Faces {
        val scaled=Bitmap.createScaledBitmap(bitmap,160,120,true)
        val frame=scaled.copy(Bitmap.Config.RGB_565,false)
        return try {
            val faces=arrayOfNulls<FaceDetector.Face>(4)
            val count=FaceDetector(160,120,4).findFaces(frame,faces)
            Faces(count,faces.filterNotNull().map { face ->
                val center=android.graphics.PointF();face.getMidPoint(center)
                FaceTrack(center.x/160,center.y/120,face.eyesDistance()*2/160)
            },emptyList(),at)
        } finally { frame.recycle();if(scaled!==bitmap) scaled.recycle() }
    }
    private fun geometryFailure(token: Long,reason: String) = synchronized(lock) {
        if(token==generation && !closed) {
            fast=Detection();cubes?.invalidate();charger?.clear();obstacles.invalidate()
            geometryStatus="Navigation vision unavailable: $reason";publish()
        }
    }
    private fun label(bitmap: Bitmap,at: Long,token: Long) {
        val client=labeler ?: return
        if(labelling || at-labelTime<1300 || token!=generation || closed) return
        labelTime=at;labelling=true
        runCatching {
            client.value.process(InputImage.fromBitmap(bitmap,0)).addOnSuccessListener { predictions ->
                synchronized(lock) {
                    if(!closed && token==generation) {
                        labels=predictions.take(3).map { it.text }
                        val confident=predictions.filter { it.confidence>=.8f && it.text.lowercase() !in broadSceneLabels }.map { it.text }.toSet()
                        groundedLabels=confident.intersect(previousLabels).filter { label -> objectBatch.any { item ->
                            at-item.at in -500..1000 && item.label.equals(label,true)
                        } }.take(3);previousLabels=confident;labelledAt=at
                        val label=predictions.firstOrNull { it.confidence>=.8f && it.text.lowercase() in setOf("cat","dog") }
                        val current=label?.let { PetObservation(if(it.text.equals("cat",true)) PetKind.CAT else PetKind.DOG,it.confidence,at) }
                        val before=petCandidate
                        if(current!=null && before!=null && current.kind==before.kind && at-before.at in 500..3500)
                            confirmedPet=current.copy(confidence=minOf(current.confidence,before.confidence))
                        petCandidate=current
                    }
                }
            }.addOnCompleteListener { labelling=false }
        }.onFailure { labelling=false }
    }
    fun clear() {
        generation++
        geometryJob?.cancel();handJob?.cancel();faceJob?.cancel();objectJob?.cancel();depthJob?.cancel()
        depth?.invalidate();depthBatch=null;markerFlow.invalidate();motion.invalidate();progress.invalidate();obstacles.invalidate();cubes?.invalidate();charger?.clear();people?.clearFrame()
        synchronized(lock) {
            lightSpot=null
            fast=Detection();faceBatch=Faces();handBatch=emptyList();objectBatch=emptyList();handAt=0;courseMarkers=emptySet();courseTower=emptyList()
            previousObjects=emptyList();previousLabels=emptySet();groundedLabels=emptyList();labelledAt=0;labelTime=0
            labels=emptyList();petCandidate=null;confirmedPet=null;geometryStatus="Waiting for camera";publish()
        }
    }
    fun close() {
        closed=true;generation++
        geometryJob?.cancel();handJob?.cancel();faceJob?.cancel();objectJob?.cancel();depthJob?.cancel()
        fun after(job: Job?,release: ()->Unit) { if(job?.isCompleted==false) job.invokeOnCompletion { release() } else release() }
        after(objectJob) { objects?.close() };after(geometryJob) { obstacles.close();markerFlow.close() };after(handJob) { hands?.close() }
        if(labeler?.isInitialized()==true) labeler.value.close()
    }
}
