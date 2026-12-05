package workshop.cozmo.arcade

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.SystemClock
import kotlin.math.*

/** Newly synthesized arrangements. Original recordings are never bundled.
 * Sakura melody reference: https://www.epiano.org/songs/sakura-sakura
 * Muss i denn melody reference: https://playwithkeyboard.com/en/songs/muss-i-denn
 * No recordings, accompaniment, or stock app media are included. */
internal enum class Song(val title: String, val notes: String = "", val beat: Double = .23, val referenceId: String? = null) {
    TWINKLE("Twinkle, Twinkle", "60 60 67 67 69 69 67:2 65 65 64 64 62 62 60:2 67 67 65 65 64 64 62:2 67 67 65 65 64 64 62:2 60 60 67 67 69 69 67:2 65 65 64 64 62 62 60:2"),
    FRERE("Frère Jacques", "60 62 64 60 60 62 64 60 64 65 67:2 64 65 67:2 67 69 67 65 64:2 60:2 67 69 67 65 64:2 60:2 60 55 60:2 60 55 60:2"),
    SAKURA("Sakura Sakura", "69 69 71:2 69 69 71:2 69 71 72 71 69 71 69 65 64 60 64 65 64 64 64 60 59:2 69 71 72 71 69 71 69 65 64 60 64 65 64 64 64 60 59:2 69 69 71:2 69 69 71:2 64 65 71 69 65 64 64:4", .3),
    MUSS("Muss i denn", "60 62 64 64 67 65 65 69 67:2 67 65 64:2 64 67 67 65 64:2 64 67 65 65 62 67 64:3 60 62 64 64 67 65 65 69 67:2 67 65 64:2 64 67 67 65 64:2 64 67 65 65 62 67 64:3 60 64 62 64 65 62 64 65 67 67 67 69 69 72 71 69 67:2 60 64 67 67 69 67 67 72 67 67 65 64:2 67 67 65 64:2 64 67 65 65 62 67 64:4"),
    MARY("Mary Had a Little Lamb", "64 62 60 62 64 64 64:2 62 62 62:2 64 67 67:2 64 62 60 62 64 64 64 64 62 62 64 62 60:2"),
    ROW("Row Your Boat", "60:2 60:2 60 62 64:2 64 62 64 65 67:3 72 72 72 67 67 67 64 64 64 60 60 60 67 65 64 62 60:3"),
    LONDON("London Bridge", "67 69 67 65 64 65 67:2 62 64 65:2 64 65 67:2 67 69 67 65 64 65 67:2 62:2 67:2 64 60:3"),
    YANKEE("Yankee Doodle", "60 60 62 64 60 64 62:2 60 60 62 64 60:2 59:2 60 60 62 64 65 64 62 60 59 55 57 59 60:2 60:2"),
    ODE("Ode to Joy", "64 64 65 67 67 65 64 62 60 60 62 64 64:2 62:2 64 64 65 67 67 65 64 62 60 60 62 64 62:2 60:2"),
    BINGO("Bingo", "67 60 60 60 67 67 69 69 67:2 64 64 65 65 64 64 62 62 60:2 67 67 69 69 67:2 64 65 65 64 64 62 62 60:2"),
    ABA_DABA("Aba Daba Honeymoon", referenceId="Singing_AbaDaba"),
    BEAUTIFUL_DREAMER("Beautiful Dreamer", referenceId="Singing_BeautifulDreamer"),
    BEETHOVENS5TH("Beethoven’s Fifth", referenceId="Singing_Beethovens5th"),
    BUFFALO_GALS("Buffalo Gals", referenceId="Singing_BuffaloGals"),
    CAMPTOWN("Camptown", referenceId="Singing_Camptown"),
    CAN_CAN1("Can-Can I", referenceId="Singing_CanCan1"),
    CAN_CAN2("Can-Can II", referenceId="Singing_CanCan2"),
    DANNY_BOY("Danny Boy", referenceId="Singing_DannyBoy"),
    ENTRY_OF_THE_GLADIATORS("Entry of the Gladiators", referenceId="Singing_EntryOfTheGladiators"),
    FARMER_IN_THE_DELL("The Farmer in the Dell", referenceId="Singing_FarmerInTheDell"),
    HELLO_MY_BABY("Hello! Ma Baby", referenceId="Singing_HelloMyBaby"),
    ITSY_BITSY_SPIDER("Itsy Bitsy Spider", referenceId="Singing_ItsyBitsySpider"),
    LA_PALOMA("La Paloma", referenceId="Singing_LaPaloma"),
    MOUNTAIN_KING("In the Hall of the Mountain King", referenceId="Singing_MountainKing"),
    MUFFIN_MAN("The Muffin Man", referenceId="Singing_MuffinMan"),
    MULBERRY_BUSH("Here We Go Round the Mulberry Bush", referenceId="Singing_MulberryBush"),
    PACHEBEL_CANON("Pachelbel’s Canon", referenceId="Singing_PachebelCanon"),
    POP_GOES_THE_WEASEL("Pop Goes the Weasel", referenceId="Singing_PopGoesTheWeasel"),
    SILVERY_MOON("By the Light of the Silvery Moon", referenceId="Singing_SilveryMoon"),
    TA_RA_RA_BOOM("Ta-ra-ra Boom-de-ay", referenceId="Singing_TaRaRaBoom"),
    TAKE_ME_OUT_TO_THE_BALLGAME("Take Me Out to the Ball Game", referenceId="Singing_TakeMeOutToTheBallgame"),
    TISKET_TASKET("A-Tisket, A-Tasket", referenceId="Singing_TisketTasket"),
    TOCCATA("Toccata", referenceId="Singing_Toccata"),
    TURKEY_IN_THE_STRAW("Turkey in the Straw", referenceId="Singing_TurkeyInTheStraw"),
    VIVALDI_SPRING("Vivaldi’s Spring", referenceId="Singing_VivaldiSpring"),
    WATER_MUSIC("Water Music", referenceId="Singing_WaterMusic"),
    WILD_ABOUT_HARRY("I’m Just Wild About Harry", referenceId="Singing_WildAboutHarry"),
    WILLIAM_TELL("William Tell", referenceId="Singing_WilliamTell"),
    YELLOW_ROSE("The Yellow Rose of Texas", referenceId="Singing_YellowRose");
    val unlockKey get() = referenceId ?: when(this) {
        SAKURA -> "Singing_Sakura"; MUSS -> "Singing_MussIDenn"
        TWINKLE -> "Singing_TwinkleTwinkle"; FRERE -> "Singing_FrereJacques"
        MARY -> "Singing_MaryHadALittleLamb"; ROW -> "Singing_RowYourBoat"
        LONDON -> "Singing_LondonBridge"; YANKEE -> "Singing_YankeeDoodle"
        ODE -> "Singing_OdeToJoy"; BINGO -> "Singing_Bingo"
        else -> error("Missing song identity")
    }

}
internal fun singingNote(midi: Int, duration: Double): List<ByteArray> {
    val rate = 22320.0
    val frequency = 440 * 2.0.pow((midi - 69) / 12.0)
    val pcm = IntArray((duration * rate).toInt()) { i ->
        val t = i / rate
        val envelope = min(1.0, t * 35) * min(1.0, (duration - t) * 25)
        val phase = 2 * PI * frequency * t + 0.035 * sin(2 * PI * 6 * t)
        val voice = sin(phase) * 0.6 + sin(phase * 2) * 0.25 + sin(phase * 3) * 0.1
        (voice * envelope * 15000).toInt()
    }
    return packLeveledSpeech(pcm)
}
internal fun RobotSession.sing(song: Song, sparked: Boolean = true) = runActivity(song.title, if (sparked) 1 else 0) {
    check(song.unlockKey in care.unlocked) { "This song unlocks in a bonus box." }
    describeActivity("Cozmo sings ${song.title}")
    val performance=withContext(Dispatchers.Default) { songScores.render(song) }
    val token=actionEpoch
    val playback=CompletableDeferred<Long>()
    if(settings.getBoolean("muted",false)) playback.complete(SystemClock.elapsedRealtime())
    else check(robot.speakSamples(performance.frames,priority=3,onStarted={ playback.complete(SystemClock.elapsedRealtime());Unit })) {
        "The speaker is busy with a higher-priority sound"
    }
    val started=withTimeoutOrNull(1000) { playback.await() } ?: error("Robot audio transport did not start")
    for((i,at) in performance.cues.withIndex()) {
        val remaining=started+at-SystemClock.elapsedRealtime()
        if(remaining>0) delay(remaining)
        check(owns(token,ControlOwner.ACTIVITY)) { "Song interrupted by control change" }
        val next=performance.cues.getOrNull(i+1) ?: performance.durationMs
        faceAt(Mood.HAPPY,if(i%2==0) -.3f else .3f,if(i%3==0) .7f else 1f,(next-at).coerceAtLeast(50))
        robot.setHead(if(i%2==0) .3f else .2f)
        if(i%4==0 && heldCubeId==null) robot.setLift(if(i%8==0) 48f else 32f)
    }
    val tail=started+performance.durationMs-SystemClock.elapsedRealtime()
    if(tail>0) delay(tail)
    if(!settings.getBoolean("muted",false)) waitUntil(2000) { !robot.speaking }
    delay(35)
    if(heldCubeId==null) robot.setLift(32f)
    care.apply("CozmoSings",freeplay=!sparked)
    describeActivity("Finished ${song.title}")
}
