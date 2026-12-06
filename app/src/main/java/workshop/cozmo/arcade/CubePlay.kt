package workshop.cozmo.arcade

import kotlin.math.*

internal data class CubePlayChoice(val trick: CubeTrick,val target: Int)
/** Scene prerequisites and actual outcomes govern autonomous trick selection. */
internal class CubePlayMemory {
    private data class Attempt(val at: Long,val failures: Int,val retryAfter: Long)
    private val attempts=mutableMapOf<CubePlayChoice,Attempt>()
    private var previous: CubePlayChoice?=null
    fun outcome(choice: CubePlayChoice,success: Boolean,now: Long) {
        val failures=if(success) 0 else (attempts[choice]?.failures ?: 0)+1
        val cooldown=if(success) 30000L else minOf(120000L,15000L*failures*failures)
        attempts[choice]=Attempt(now,failures,now+cooldown)
        previous=choice
    }
    fun choose(poses: List<CubePose>,now: Long,confidence: Float): CubePlayChoice? {
        val observed=poses.filter { now-it.at in 0..499 && it.reliable }.mapNotNull { p -> p.robotPoint(center=true)?.let { p to it } }
        val ground=observed.filter { it.second.height in 8.0..38.0 }
        val candidates=mutableListOf<Pair<CubePlayChoice,Double>>()
        fun add(trick: CubeTrick,target: Int,score: Double) { candidates+=CubePlayChoice(trick,target) to score }
        for((cube,point) in ground) {
            val proximity=hypot(point.forward,point.right)/150
            add(CubeTrick.CARRY,cube.cubeId,32-proximity)
            add(CubeTrick.ROLL,cube.cubeId,35-proximity)
            add(CubeTrick.WORKOUT,cube.cubeId,25-proximity)
            add(CubeTrick.WHEELIE,cube.cubeId,28-proximity)
            if(confidence>=0 && ground.any { (other,q) -> other.cubeId!=cube.cubeId && hypot(point.forward-q.forward,point.right-q.right) in 70.0..400.0 })
                add(CubeTrick.STACK,cube.cubeId,34.0+confidence*10.0-proximity)
            val top=observed.any { (other,q) -> other.cubeId!=cube.cubeId && q.height-point.height>25 && hypot(point.forward-q.forward,point.right-q.right)<30 }
            if(top) add(CubeTrick.KNOCK,cube.cubeId,47-proximity)
        }
        if(confidence>.25f && ground.size>=3) {
            for((top,_) in ground) {
                val bases=ground.filter { it.first.cubeId!=top.cubeId }
                if(bases.size>=2 && hypot(bases[0].second.forward-bases[1].second.forward,bases[0].second.right-bases[1].second.right) in 39.0..400.0)
                    add(CubeTrick.PYRAMID,top.cubeId,40.0+confidence*10.0)
            }
        }
        return candidates.filter { (choice,_) -> now>=(attempts[choice]?.retryAfter ?: 0L) }
            .maxByOrNull { (choice,score) ->
                val lastTrick=attempts.filterKeys { it.trick==choice.trick }.values.maxOfOrNull { it.at }
                val repeatPenalty=lastTrick?.let { (1.0-(now-it)/180000.0).coerceIn(0.0,1.0)*18 } ?: 0.0
                score-repeatPenalty-(if(choice==previous) 12 else 0)
            }?.first
    }
}
