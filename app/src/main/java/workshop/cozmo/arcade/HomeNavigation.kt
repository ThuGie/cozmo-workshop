package workshop.cozmo.arcade

import android.os.SystemClock
import androidx.compose.runtime.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlin.math.*

/** A session-local dock anchor. Never persisted across pickup or localization loss. */
internal class ChargerHome {
    data class Anchor(val position: MapPoint,val heading: Double,val generation: Long,val at: Long)
    var anchor by mutableStateOf<Anchor?>(null); private set
    var status by mutableStateOf("Home unknown · connect while on the charger"); private set
    private var previous: MapPoint?=null
    private var travel=0.0
    private var wasOnCharger=false
    fun invalidate(reason: String) {
        anchor=null;previous=null;travel=0.0;wasOnCharger=false
        status="Home unknown · $reason"
    }
    fun observe(state: Telemetry,world: LocalWorld,now: Long) {
        if(state.pickedUp || state.falling) { invalidate("robot moved by hand"); return }
        val current=MapPoint(state.x.toDouble(),state.y.toDouble())
        previous?.let { travel+=hypot(current.x-it.x,current.y-it.y) }
        previous=current
        if(state.onCharger && !wasOnCharger) {
            anchor=Anchor(current,state.heading.toDouble(),world.generation,now)
            travel=0.0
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
        check(robot.detection.fresh) { "Fresh camera observations required" }
        return robot.telemetry!!
    }
    try {
        var reached=false
        for(attempt in 0..2) {
            val route=navigationWorld.route(navigationWorld.robotPosition(state()),goal,SystemClock.elapsedRealtime(),clearance)
                ?: error("No route around observed objects")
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
                    if(turning) robot.drive(0,if(delta>0) 1 else -1,40f)
                    else robot.drive(1,0,if(distance<65) 35f else 80f)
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
            if(abs(wrapped)<.06) break
            if(abs(atan2(sin((current.heading-previous).toDouble()),cos((current.heading-previous).toDouble())))>.015) {
                progressAt=now;previous=current.heading
            }
            check(now-progressAt<1000) { "Final alignment stalled" }
            robot.drive(0,if(wrapped>0) 1 else -1,30f);delay(65)
        }
    } finally { if(owns(token,ControlOwner.ACTIVITY)) robot.stop() }
}

internal fun RobotSession.findHome() {
    if(robot.telemetry?.onCharger==true) { describeActivity("Already home");return }
    if(!home.available(navigationWorld)) { describeActivity(home.status);return }
    runActivity("Find home") {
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
            while(SystemClock.elapsedRealtime()-started<5500) {
                if(!owns(token,ControlOwner.ACTIVITY)) throw CancellationException("Control changed")
                check(robot.telemetryFresh) { "Docking telemetry stopped" }
                val state=robot.telemetry ?: error("Robot state lost")
                if(state.onCharger) { docked=true;break }
                check(!state.unsafe) { "Docking stopped by safety sensors" }
                check(navigationWorld.generation==anchor.generation) { "Dock localization lost" }
                check(hypot(state.x-initial.x,state.y-initial.y)<145) { "Docking distance exceeded" }
                val error=atan2(sin((state.heading-initial.heading).toDouble()),cos((state.heading-initial.heading).toDouble()))
                check(abs(error)<.12) { "Dock alignment drifted" }
                robot.drive(-1,0,25f);delay(65)
            }
            robot.stop()
            check(docked) { "Charger contacts not reached" }
            val charging=waitUntil(3000) { robot.telemetryFresh && robot.telemetry?.charging==true }
            describeActivity(if(charging) "Home · charging confirmed" else "Home contacts detected · charging not confirmed")
            vocal(if(charging) VoiceIntent.DELIGHT else VoiceIntent.CONFUSED,if(charging) Mood.HAPPY else Mood.CURIOUS)
        } finally {
            if(owns(token,ControlOwner.ACTIVITY)) robot.stop()
            if(!docked) home.failed()
        }
    }
}
