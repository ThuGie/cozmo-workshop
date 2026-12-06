package workshop.cozmo.arcade

import android.os.SystemClock
import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.*

/** A session-local dock anchor. Never persisted across pickup or localization loss. */
internal class ChargerHome(private val prefs: android.content.SharedPreferences) {
    data class Anchor(val position: MapPoint,val heading: Double,val generation: Long,val at: Long)
    var anchor by mutableStateOf<Anchor?>(null); private set
    var status by mutableStateOf("Home unknown Â· connect while on the charger"); private set
    private var previous: MapPoint?=null
    private var travel=0.0
    private var wasOnCharger=false
    private var calibratedFromContact=false
    private var samples=0
    private var lastStickerAt=0L
    private var candidateProfile: Triple<Double,Double,Double>?=null
    private var visualCandidate: Pair<MapPoint,Double>?=null
    private var visualSamples=0
    var visualSeenAt=0L;private set
    private fun angle(value: Double)=atan2(sin(value),cos(value))
    init {
        if(prefs.getInt("dock-calibration-schema",0)!=2) {
            prefs.edit().remove("dock-marker-forward").remove("dock-marker-side").remove("dock-marker-heading").apply()
        }
    }
    val visuallyCalibrated get()=prefs.getInt("dock-calibration-schema",0)==2 && prefs.contains("dock-marker-forward")
    fun observeSticker(seen: ChargerObservation?,world: LocalWorld,now: Long) {
        if(seen==null || seen.at==lastStickerAt || now-seen.at !in 0..650) return
        if(seen.at-lastStickerAt>700) { visualCandidate=null;visualSamples=0;candidateProfile=null;samples=0 }
        lastStickerAt=seen.at
        val (marker,markerHeading)=seen.worldPose() ?: return
        val c=cos(markerHeading);val sn=sin(markerHeading)
        val current=anchor
        if(current!=null && calibratedFromContact && current.generation==world.generation &&
            !visuallyCalibrated && now-current.at<90000 && travel<450) {
            val dx=current.position.x-marker.x;val dy=current.position.y-marker.y
            val f=dx*c+dy*sn;val side=-dx*sn+dy*c
            val rotation=atan2(sin(current.heading-markerHeading),cos(current.heading-markerHeading))
            val before=candidateProfile
            if(before==null || hypot(f-before.first,side-before.second)>10 || abs(angle(rotation-before.third))>.1) {
                candidateProfile=Triple(f,side,rotation);samples=1
            } else {
                samples++
                candidateProfile=Triple(before.first+(f-before.first)/samples,before.second+(side-before.second)/samples,
                    angle(before.third+angle(rotation-before.third)/samples))
            }
            val average=candidateProfile!!
            if(samples>=4 && hypot(average.first,average.second)<200) {
                prefs.edit().putFloat("dock-marker-forward",average.first.toFloat()).putFloat("dock-marker-side",average.second.toFloat())
                    .putFloat("dock-marker-heading",average.third.toFloat()).putInt("dock-calibration-schema",2).apply()
                visualSeenAt=seen.at
                status="Charger sticker calibrated from confirmed dock position"
            }
        } else if(visuallyCalibrated) {
            val f=prefs.getFloat("dock-marker-forward",0f).toDouble()
            val side=prefs.getFloat("dock-marker-side",0f).toDouble()
            val rotation=prefs.getFloat("dock-marker-heading",0f).toDouble()
            val position=MapPoint(marker.x+c*f-sn*side,marker.y+sn*f+c*side)
            val heading=angle(markerHeading+rotation)
            val before=visualCandidate
            if(before==null || hypot(position.x-before.first.x,position.y-before.first.y)>12 || abs(angle(heading-before.second))>.08) {
                visualCandidate=position to heading;visualSamples=1
            } else {
                visualSamples++
                visualCandidate=MapPoint(before.first.x+(position.x-before.first.x)/visualSamples,
                    before.first.y+(position.y-before.first.y)/visualSamples) to angle(before.second+angle(heading-before.second)/visualSamples)
            }
            if(visualSamples>=3) {
                val confirmed=visualCandidate!!
                visualSeenAt=seen.at
                if(current==null || hypot(confirmed.first.x-current.position.x,confirmed.first.y-current.position.y)>20 ||
                    abs(angle(confirmed.second-current.heading))>.06) {
                    anchor=Anchor(confirmed.first,confirmed.second,world.generation,now)
                    previous=null;travel=0.0;calibratedFromContact=false
                    status=if(current==null) "Home reacquired from charger sticker" else "Home position corrected from charger sticker"
                }
            }
        }
    }
    fun forgetStickerCalibration() {
        prefs.edit().remove("dock-marker-forward").remove("dock-marker-side").remove("dock-marker-heading").remove("dock-calibration-schema").apply()
        samples=0;candidateProfile=null
        invalidate("sticker calibration cleared")
    }
    fun invalidate(reason: String) {
        anchor=null;previous=null;travel=0.0;wasOnCharger=false;calibratedFromContact=false;samples=0;candidateProfile=null
        visualCandidate=null;visualSamples=0;visualSeenAt=0L
        status="Home unknown Â· $reason"
    }
    fun observe(state: Telemetry,world: LocalWorld,now: Long) {
        if(state.pickedUp || state.falling) { invalidate("robot moved by hand"); return }
        val current=MapPoint(state.x.toDouble(),state.y.toDouble())
        previous?.let { travel+=hypot(current.x-it.x,current.y-it.y) }
        previous=current
        if(state.onCharger && !wasOnCharger) {
            anchor=Anchor(current,state.heading.toDouble(),world.generation,now)
            travel=0.0;calibratedFromContact=true
            status="Home remembered for this session"
        }
        wasOnCharger=state.onCharger
        if(anchor?.generation!=null && anchor?.generation!=world.generation) invalidate("localization changed")
        else if(anchor!=null && (now-anchor!!.at>15*60_000 || travel>3000)) invalidate("dock position needs refreshing")
    }
    fun available(world: LocalWorld)=anchor?.generation==world.generation && anchor!=null
    fun failed() { invalidate("docking not confirmed; place Cozmo on his charger") }
}

/** Feedback-controlled local route shared by home and future placement actions. */
internal suspend fun RobotSession.navigateToPose(goal: MapPoint,heading: Double,timeoutMs: Long=30000) {
    val token=actionEpoch
    val generation=navigationWorld.generation
    val deadline=SystemClock.elapsedRealtime()+timeoutMs
    val clearance=if(heldCubeId==null) 60.0 else 75.0
    fun state(): Telemetry {
        if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
        check(SystemClock.elapsedRealtime()<deadline) { "Route timed out" }
        check(navigationWorld.generation==generation) { "Localization changed" }
        check(robot.telemetryFresh && robot.telemetry?.blocked==false) { "Movement interrupted" }
        check(robot.cameraFresh && robot.detection.fresh && robot.detection.navigationReady) { "Fresh calibrated camera observations required" }
        return robot.telemetry!!
    }
    try {
        var reached=false
        for(attempt in 0..2) {
            val route=planObservedRoute(goal,clearance)
                ?: error("No observed clear route. Give Cozmo a clear view of the floor.")
            var obstructed=false
            for(target in route) {
                var lastPosition=navigationWorld.robotPosition(state())
                var lastHeading=state().heading
                var progressAt=SystemClock.elapsedRealtime()
                var previousTurning=false
                while(true) {
                    val current=state();val now=SystemClock.elapsedRealtime()
                    val position=navigationWorld.robotPosition(current)
                    val distance=hypot(target.x-position.x,target.y-position.y)
                    if(distance<15) { robot.stop();break }
                    if(!navigationWorld.segmentClear(position,target,now,clearance)) { robot.stop();obstructed=true;break }
                    val desired=navigationWorld.rawHeading(atan2(target.y-position.y,target.x-position.x))
                    val delta=atan2(sin(desired-current.heading),cos(desired-current.heading))
                    val turning=abs(delta)>.12
                    if(turning!=previousTurning) { progressAt=now;previousTurning=turning }
                    val progressed=if(turning) abs(atan2(sin((current.heading-lastHeading).toDouble()),cos((current.heading-lastHeading).toDouble())))>.02
                        else hypot(position.x-lastPosition.x,position.y-lastPosition.y)>3
                    if(progressed) { progressAt=now;lastPosition=position;lastHeading=current.heading }
                    check(now-progressAt<1000) { "Route made no measured progress" }
                    val speed=if(abs(delta)>.4) 0f else (distance*1.2).toFloat().coerceIn(20f,RobotMotion.MAX_WHEEL_MMPS)
                    robot.driveVelocity(speed,(delta*2.4).toFloat().coerceIn(-1.4f,1.4f))
                    delay(65)
                }
                if(obstructed) break
            }
            if(!obstructed) { reached=true;break }
            delay(200)
        }
        check(reached) { "Route remained blocked" }
        var previous=state().heading
        var progressAt=SystemClock.elapsedRealtime()
        while(true) {
            val current=state();val now=SystemClock.elapsedRealtime()
            val delta=navigationWorld.rawHeading(heading)-current.heading
            val wrapped=atan2(sin(delta),cos(delta))
            if(abs(wrapped)<.035) break
            if(abs(atan2(sin((current.heading-previous).toDouble()),cos((current.heading-previous).toDouble())))>.015) {
                progressAt=now;previous=current.heading
            }
            check(now-progressAt<1000) { "Final alignment stalled" }
            robot.driveVelocity(0f,(wrapped*2.5).toFloat().coerceIn(-1f,1f));delay(65)
        }
    } finally { if(owns(token,ControlOwner.ACTIVITY)) robot.stop() }
}

internal fun RobotSession.findHome() {
    if(robot.telemetry?.onCharger==true) { describeActivity("Already home");return }
    runActivity("Find home") {
        if(!home.available(navigationWorld) || home.visuallyCalibrated && SystemClock.elapsedRealtime()-home.visualSeenAt>1500) {
            check(home.visuallyCalibrated) { "Charger sticker needs calibration. Start on the charger once, then let Cozmo learn its view." }
            describeActivity("Looking for the charger sticker")
            val searchToken=actionEpoch
            val state=robot.telemetry ?: error("Robot state lost")
            val remembered=home.anchor?.position
            val start=remembered?.let { atan2(it.y-state.y,it.x-state.x) } ?: state.heading.toDouble()
            val searchStarted=SystemClock.elapsedRealtime()
            try {
                for(offset in listOf(0.0,.6,-.6,1.2,-1.2,2.1,-2.1,3.0)) {
                    check(headTo(-.1f)) { "Couldn't look for home" }
                    if(offset!=0.0 || remembered!=null) {
                        val end=SystemClock.elapsedRealtime()+3500
                        while(SystemClock.elapsedRealtime()<end) {
                            check(owns(searchToken,ControlOwner.ACTIVITY) && robot.telemetryFresh && robot.telemetry?.blocked==false) { "Home search interrupted" }
                            val state=robot.telemetry ?: error("Robot state lost")
                            val delta=atan2(sin(start+offset-state.heading),cos(start+offset-state.heading))
                            if(abs(delta)<.1) break
                            robot.drive(0,if(delta>0) 1 else -1,25f);delay(65)
                        }
                    }
                    robot.stop()
                    if(waitUntil(1600) { home.available(navigationWorld) && home.visualSeenAt>searchStarted }) break
                }
            } finally { if(owns(searchToken,ControlOwner.ACTIVITY)) robot.stop() }
            check(home.available(navigationWorld) && home.visualSeenAt>searchStarted) { "Charger sticker not found. Place Cozmo where he can see it and retry." }
        }
        check(heldCubeId==null) { "Put down the held cube before returning home" }
        val anchor=home.anchor ?: error("Home position lost")
        val token=actionEpoch
        var docked=false
        try {
            describeActivity("Returning to the remembered charger position")
            vocal(VoiceIntent.REQUEST,Mood.CURIOUS)
            val dock=navigationWorld.mapPoint(anchor.position)
            val heading=navigationWorld.mapHeading(anchor.heading)
            val staging=MapPoint(dock.x+cos(heading)*105,dock.y+sin(heading)*105)
            navigateToPose(staging,heading)
            check(home.anchor==anchor && home.available(navigationWorld)) { "Home position changed" }
            describeActivity("Backing toward charger contacts")
            check(liftTo(32f)) { "Lift could not lower for docking" }
            val started=SystemClock.elapsedRealtime()
            val initial=robot.telemetry ?: error("Robot state lost")
            while(SystemClock.elapsedRealtime()-started<8000) {
                if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
                check(robot.telemetryFresh) { "Docking telemetry stopped" }
                val state=robot.telemetry ?: error("Robot state lost")
                if(state.onCharger) { docked=true;break }
                check(!state.unsafe) { "Docking stopped by safety sensors" }
                check(navigationWorld.generation==anchor.generation) { "Dock localization lost" }
                check(hypot(state.x-initial.x,state.y-initial.y)<145) { "Docking distance exceeded" }
                val rawHeading=navigationWorld.rawHeading(heading)
                val error=atan2(sin(rawHeading-state.heading),cos(rawHeading-state.heading))
                check(abs(error)<.12) { "Dock alignment drifted" }
                val travelled=hypot(state.x-initial.x,state.y-initial.y)
                robot.driveVelocity(if(travelled<65) -25f else -16f,(error*2.2).toFloat().coerceIn(-.25f,.25f));delay(65)
            }
            robot.stop()
            check(docked) { "Charger contacts not reached" }
            val charging=waitUntil(3000) { robot.telemetryFresh && robot.telemetry?.charging==true }
            describeActivity(if(charging) "Home Â· charging confirmed" else "Home contacts detected Â· charging not confirmed")
            vocal(if(charging) VoiceIntent.DELIGHT else VoiceIntent.CONFUSED,if(charging) Mood.HAPPY else Mood.CURIOUS)
        } finally {
            if(owns(token,ControlOwner.ACTIVITY)) robot.stop()
            if(!docked) home.failed()
        }
    }
}
