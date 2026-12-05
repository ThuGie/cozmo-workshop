package workshop.cozmo.arcade

import kotlin.math.*

/** Independent renderer covering the stock engine's nineteen eye controls.
 * Values are authored here; no stock eye artwork or animation is bundled. */
internal data class EyeParameters(
    val centerX: Float=0f,val centerY: Float=0f,val scaleX: Float=1f,val scaleY: Float=1f,val angle: Float=0f,
    val lowerInnerX: Float=.5f,val lowerInnerY: Float=.5f,
    val upperInnerX: Float=.5f,val upperInnerY: Float=.5f,
    val upperOuterX: Float=.5f,val upperOuterY: Float=.5f,
    val lowerOuterX: Float=.5f,val lowerOuterY: Float=.5f,
    val upperLidY: Float=0f,val upperLidAngle: Float=0f,val upperLidBend: Float=0f,
    val lowerLidY: Float=0f,val lowerLidAngle: Float=0f,val lowerLidBend: Float=0f
)
internal data class FaceParameters(val left: EyeParameters=EyeParameters(),val right: EyeParameters=EyeParameters(),
    val centerX: Float=0f,val centerY: Float=0f,val scaleX: Float=1f,val scaleY: Float=1f,val angle: Float=0f)
internal object ProceduralEyes {
    private val profiles = Mood.entries.associateWith { mood ->
        val eye=when(mood) {
            Mood.HAPPY -> EyeParameters(scaleY=.8f,lowerLidY=.32f,lowerLidBend=-.3f)
            Mood.SAD -> EyeParameters(scaleY=.8f,upperLidY=.28f,upperLidAngle=-.22f,lowerLidY=.08f)
            Mood.ANGRY -> EyeParameters(scaleY=.85f,upperLidY=.32f,upperLidAngle=.35f,
                upperInnerX=.08f,upperInnerY=.08f,upperOuterX=.15f,upperOuterY=.15f)
            Mood.SURPRISED -> EyeParameters(scaleX=.8f,scaleY=1.15f,
                lowerInnerX=1f,lowerInnerY=1f,upperInnerX=1f,upperInnerY=1f,
                upperOuterX=1f,upperOuterY=1f,lowerOuterX=1f,lowerOuterY=1f)
            Mood.SLEEPY -> EyeParameters(scaleY=.36f,upperLidY=.42f,lowerLidY=.25f)
            Mood.CURIOUS -> EyeParameters(scaleX=.9f,scaleY=1f)
            Mood.EXCITED -> EyeParameters(scaleX=1.05f,scaleY=1.05f,lowerLidY=.16f,lowerLidBend=-.3f,
                upperInnerX=.15f,upperInnerY=.15f,upperOuterX=.15f,upperOuterY=.15f)
        }
        FaceParameters(eye,eye.copy(upperLidAngle=-eye.upperLidAngle,
            scaleY=if(mood==Mood.CURIOUS) .8f else eye.scaleY))
    }
    fun profile(mood: Mood)=profiles.getValue(mood)
    fun blend(from: FaceParameters,to: FaceParameters,t: Float): FaceParameters {
        fun mix(a: Float,b: Float)=a+(b-a)*t.coerceIn(0f,1f)
        fun eye(a: EyeParameters,b: EyeParameters)=EyeParameters(
            mix(a.centerX,b.centerX),mix(a.centerY,b.centerY),mix(a.scaleX,b.scaleX),mix(a.scaleY,b.scaleY),mix(a.angle,b.angle),
            mix(a.lowerInnerX,b.lowerInnerX),mix(a.lowerInnerY,b.lowerInnerY),
            mix(a.upperInnerX,b.upperInnerX),mix(a.upperInnerY,b.upperInnerY),
            mix(a.upperOuterX,b.upperOuterX),mix(a.upperOuterY,b.upperOuterY),
            mix(a.lowerOuterX,b.lowerOuterX),mix(a.lowerOuterY,b.lowerOuterY),
            mix(a.upperLidY,b.upperLidY),mix(a.upperLidAngle,b.upperLidAngle),mix(a.upperLidBend,b.upperLidBend),
            mix(a.lowerLidY,b.lowerLidY),mix(a.lowerLidAngle,b.lowerLidAngle),mix(a.lowerLidBend,b.lowerLidBend))
        return FaceParameters(eye(from.left,to.left),eye(from.right,to.right),
            mix(from.centerX,to.centerX),mix(from.centerY,to.centerY),mix(from.scaleX,to.scaleX),mix(from.scaleY,to.scaleY),mix(from.angle,to.angle))
    }

    fun vocalFrame(intent: VoiceIntent, seconds: Float): FaceParameters {
        val progress=(seconds/intent.duration.toFloat()).coerceIn(0f,1f)
        val pulse=sin(progress*PI*intent.syllables).toFloat().let { it*it }
        val base=profile(when(intent) {
            VoiceIntent.FRUSTRATION,VoiceIntent.REFUSAL -> Mood.ANGRY
            VoiceIntent.DISAPPOINTMENT,VoiceIntent.SIGH,VoiceIntent.BORED,VoiceIntent.LOSE,VoiceIntent.LOW_BATTERY -> Mood.SAD
            VoiceIntent.YAWN,VoiceIntent.SNORE,VoiceIntent.SLEEP -> Mood.SLEEPY
            VoiceIntent.SURPRISE,VoiceIntent.ALARM,VoiceIntent.PICKUP,VoiceIntent.FEAR,VoiceIntent.PAIN -> Mood.SURPRISED
            VoiceIntent.FIRETRUCK -> Mood.EXCITED
            VoiceIntent.DELIGHT,VoiceIntent.LAUGH,VoiceIntent.GIGGLE,VoiceIntent.REWARD,VoiceIntent.WIN,VoiceIntent.PRIDE,VoiceIntent.PUTDOWN -> Mood.HAPPY
            else -> Mood.CURIOUS
        })
        fun shape(eye: EyeParameters, side: Float): EyeParameters = when(intent) {
            VoiceIntent.GREETING,VoiceIntent.CONNECT,VoiceIntent.PUTDOWN -> eye.copy(scaleY=.8f+.25f*pulse,lowerLidY=.16f,centerY=-pulse)
            VoiceIntent.CURIOUS,VoiceIntent.THINK -> eye.copy(scaleY=if(side<0) 1.08f else .78f,centerY=side*1.5f*pulse)
            VoiceIntent.ANTICIPATION -> eye.copy(scaleX=.9f,scaleY=.85f+.2f*progress,upperLidY=.12f*(1-progress))
            VoiceIntent.EFFORT -> eye.copy(scaleY=.7f+.15f*pulse,upperLidY=.12f,upperLidAngle=side*.16f)
            VoiceIntent.SURPRISE,VoiceIntent.PICKUP,VoiceIntent.PAIN -> eye.copy(scaleY=1.05f+.2f*(1-progress),scaleX=.8f+.15f*progress)
            VoiceIntent.DELIGHT,VoiceIntent.WIN,VoiceIntent.PRIDE -> eye.copy(scaleY=.85f+.2f*pulse,lowerLidY=.25f,lowerLidBend=-.3f)
            VoiceIntent.FRUSTRATION -> eye.copy(centerY=pulse,upperLidAngle=side*.3f)
            VoiceIntent.DISAPPOINTMENT,VoiceIntent.LOSE,VoiceIntent.GOODBYE,VoiceIntent.LOW_BATTERY -> eye.copy(centerY=2*progress,scaleY=.9f-.15f*progress)
            VoiceIntent.LAUGH,VoiceIntent.GIGGLE -> eye.copy(scaleY=.55f+.35f*pulse,lowerLidY=.3f,centerY=-pulse)
            VoiceIntent.SIGH -> eye.copy(scaleY=.7f-.25f*progress,centerY=progress*2)
            VoiceIntent.YAWN -> eye.copy(scaleY=.25f+.45f*sin(progress*PI).toFloat(),upperLidY=.25f)
            VoiceIntent.SNORE,VoiceIntent.CHARGING -> eye.copy(scaleY=.15f+.12f*pulse,upperLidY=.15f)
            VoiceIntent.SLEEP -> eye.copy(scaleY=.3f-.2f*progress,upperLidY=.1f)
            VoiceIntent.SNACK -> eye.copy(scaleY=.8f+.2f*pulse,lowerLidY=.2f,centerY=pulse)
            VoiceIntent.CHECKUP -> eye.copy(scaleX=.85f+.15f*pulse,centerX=side*pulse)
            VoiceIntent.REQUEST -> eye.copy(scaleY=.85f+.25f*pulse,centerY=-1.5f*pulse,upperLidY=.1f*(1-progress))
            VoiceIntent.REFUSAL -> eye.copy(centerX=sin(progress*PI*4).toFloat()*3,upperLidY=.25f,upperLidAngle=side*.16f)
            VoiceIntent.BORED -> eye.copy(scaleY=.55f+.1f*pulse,upperLidY=.2f,centerY=1.5f)
            VoiceIntent.CONFUSED -> eye.copy(scaleY=if(side<0) .7f else 1.1f,centerY=side*1.5f,upperLidY=if(side<0) .2f else 0f)
            VoiceIntent.REWARD -> eye.copy(scaleY=.85f+.25f*pulse,lowerLidY=.22f,centerY=-pulse)
            VoiceIntent.ALARM -> eye.copy(scaleX=.8f+.2f*pulse,scaleY=1.1f+.15f*pulse)
            VoiceIntent.CAT -> eye.copy(scaleY=.7f+.2f*pulse,upperLidY=.16f,centerY=side*pulse)
            VoiceIntent.WAKE -> eye.copy(scaleY=.12f+.9f*progress,upperLidY=.3f*(1-progress))
            VoiceIntent.FEAR -> eye.copy(scaleX=.75f,scaleY=1.15f,centerX=sin(seconds*55)*.6f)
            VoiceIntent.DIZZY -> eye.copy(centerX=cos(progress*PI*5).toFloat()*3,centerY=sin(progress*PI*5).toFloat()*3,angle=side*progress*18)
            VoiceIntent.HICCUP -> eye.copy(scaleY=.6f+.5f*pulse,centerY=-3*pulse)
            VoiceIntent.SNEEZE -> eye.copy(scaleY=if(progress<.7f) .9f-progress else .08f+.9f*(progress-.7f)/.3f,centerY=if(progress<.7f) -progress else 2f)
            VoiceIntent.FIRETRUCK -> eye.copy(scaleY=.85f+.2f*pulse,centerX=side*sin(seconds*8)*1.5f,lowerLidY=.16f)
            VoiceIntent.DOG -> eye.copy(scaleY=.95f+.2f*pulse,scaleX=.9f,lowerLidY=.1f*pulse)
        }
        return base.copy(left=shape(base.left,-1f),right=shape(base.right,1f),
            angle=if(intent==VoiceIntent.CONFUSED) sin(progress*PI*2).toFloat()*7 else 0f)
    }
    fun render(mood: Mood,gaze: Float=0f,openness: Float=1f): BooleanArray =
        render(profile(mood),gaze,openness)
    fun render(face: FaceParameters,gaze: Float=0f,openness: Float=1f): BooleanArray {
        val result=BooleanArray(128*32)
        val fa=face.angle*PI/180;val fc=cos(fa);val fs=sin(fa)
        for(y in 0..31) for(x in 0..127) {
            val dx=x-63.5-face.centerX;val dy=y-15.5-face.centerY
            val fx=(dx*fc+dy*fs)/face.scaleX.coerceAtLeast(.05f)+63.5
            val fy=(-dx*fs+dy*fc)/face.scaleY.coerceAtLeast(.05f)+15.5
            result[y*128+x]=eye(fx,fy,face.left,true,gaze,openness) || eye(fx,fy,face.right,false,gaze,openness)
        }
        return result
    }
    fun overlay(pixels: BooleanArray,intent: VoiceIntent,seconds: Float) {
        val progress=(seconds/intent.duration.toFloat()).coerceIn(0f,1f)
        fun dot(x: Int,y: Int) { if(x in 0..127 && y in 0..31) pixels[y*128+x]=true }
        fun line(x: Int,y: Int,dx: Int,dy: Int,length: Int) { repeat(length) { dot(x+dx*it,y+dy*it) } }
        when(intent) {
            VoiceIntent.REWARD,VoiceIntent.WIN,VoiceIntent.PRIDE -> {
                val size=(2+sin(progress*PI)*3).toInt()
                for((x,y) in listOf(12 to 12,64 to 6,115 to 17)) {
                    line(x-size,y,1,0,size*2+1);line(x,y-size,0,1,size*2+1)
                    if(progress in .2f.. .8f) { dot(x-2,y-2);dot(x+2,y+2) }
                }
            }
            VoiceIntent.SNACK -> {
                line(34,28,1,0,60);line(34,31,1,0,60)
                line(34,28,0,1,4);line(93,28,0,1,4)
                line(36,29,1,0,(56*progress).toInt());line(36,30,1,0,(56*progress).toInt())
            }
            VoiceIntent.CHECKUP -> {
                val x=(8+progress*111).toInt()
                line(x,2,0,1,4);line(x,26,0,1,4)
                line(5,2,1,0,5);line(118,29,1,0,5)
            }
            VoiceIntent.CHARGING,VoiceIntent.LOW_BATTERY -> {
                line(50,27,1,0,27);line(50,31,1,0,27)
                line(50,27,0,1,5);line(76,27,0,1,5);line(77,28,0,1,3)
                val fill=if(intent==VoiceIntent.CHARGING) (24*progress).toInt() else 3
                if(intent==VoiceIntent.CHARGING || (seconds*4).toInt()%2==0)
                    for(y in 28..30) line(52,y,1,0,fill)
            }
            VoiceIntent.FIRETRUCK -> {
                val x=if((seconds*4).toInt()%2==0) 10 else 111
                line(x,4,1,0,7);line(x,7,1,0,7)
                line(x,4,0,1,4);line(x+6,4,0,1,4)
                line(x+3,0,0,1,2)
            }
            VoiceIntent.SLEEP,VoiceIntent.SNORE -> {
                val x=104+(progress*6).toInt();val y=9-(progress*5).toInt()
                line(x,y,1,0,6);line(x+5,y,-1,1,6);line(x,y+5,1,0,6)
            }
            else -> Unit
        }
    }
    private fun eye(x: Double,y: Double,p: EyeParameters,left: Boolean,gaze: Float,openness: Float): Boolean {
        val dx=x-(if(left) 42 else 86)-p.centerX-gaze.coerceIn(-1f,1f)*7
        val dy=y-15.5-p.centerY
        val angle=p.angle*PI/180;val c=cos(angle);val s=sin(angle)
        val xx=(dx*c+dy*s)/p.scaleX.coerceAtLeast(.05f)
        val yy=(-dx*s+dy*c)/(p.scaleY*openness.coerceIn(.08f,1.3f)).coerceAtLeast(.04f)
        val w=12.0;val h=10.0
        if(abs(xx)>w || abs(yy)>h) return false
        val inner=if(left) xx>0 else xx<0
        val rx=(if(yy<0) { if(inner) p.upperInnerX else p.upperOuterX } else { if(inner) p.lowerInnerX else p.lowerOuterX }).coerceIn(0f,1f)*w
        val ry=(if(yy<0) { if(inner) p.upperInnerY else p.upperOuterY } else { if(inner) p.lowerInnerY else p.lowerOuterY }).coerceIn(0f,1f)*h
        if(rx>.01 && ry>.01 && abs(xx)>w-rx && abs(yy)>h-ry) {
            if(((abs(xx)-(w-rx))/rx).pow(2)+((abs(yy)-(h-ry))/ry).pow(2)>1) return false
        }
        val curve=1-(xx/w).pow(2)
        val top=-h+p.upperLidY*2*h+tan(p.upperLidAngle.toDouble())*xx+p.upperLidBend*h*curve
        val bottom=h-p.lowerLidY*2*h+tan(p.lowerLidAngle.toDouble())*xx+p.lowerLidBend*h*curve
        return yy>=top && yy<=bottom
    }
}
