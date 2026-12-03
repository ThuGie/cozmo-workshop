package workshop.cozmo.arcade

import kotlinx.coroutines.delay
import kotlin.math.*

/** Newly synthesized arrangements of traditional public-domain melodies. */
internal enum class Song(val title: String, val notes: String) {
    TWINKLE("Twinkle, Twinkle", "60 60 67 67 69 69 67:2 65 65 64 64 62 62 60:2 67 67 65 65 64 64 62:2 67 67 65 65 64 64 62:2 60 60 67 67 69 69 67:2 65 65 64 64 62 62 60:2"),
    FRERE("Frère Jacques", "60 62 64 60 60 62 64 60 64 65 67:2 64 65 67:2 67 69 67 65 64:2 60:2 67 69 67 65 64:2 60:2 60 55 60:2 60 55 60:2"),
    MARY("Mary Had a Little Lamb", "64 62 60 62 64 64 64:2 62 62 62:2 64 67 67:2 64 62 60 62 64 64 64 64 62 62 64 62 60:2"),
    ROW("Row Your Boat", "60:2 60:2 60 62 64:2 64 62 64 65 67:3 72 72 72 67 67 67 64 64 64 60 60 60 67 65 64 62 60:3"),
    LONDON("London Bridge", "67 69 67 65 64 65 67:2 62 64 65:2 64 65 67:2 67 69 67 65 64 65 67:2 62:2 67:2 64 60:3"),
    YANKEE("Yankee Doodle", "60 60 62 64 60 64 62:2 60 60 62 64 60:2 59:2 60 60 62 64 65 64 62 60 59 55 57 59 60:2 60:2"),
    ODE("Ode to Joy", "64 64 65 67 67 65 64 62 60 60 62 64 64:2 62:2 64 64 65 67 67 65 64 62 60 60 62 64 62:2 60:2"),
    BINGO("Bingo", "67 60 60 60 67 67 69 69 67:2 64 64 65 65 64 64 62 62 60:2 67 67 69 69 67:2 64 65 65 64 64 62 62 60:2");
    val unlockKey get() = when(this) {
        TWINKLE -> "Singing_TwinkleTwinkle"; FRERE -> "Singing_FrereJacques"
        MARY -> "Singing_MaryHadALittleLamb"; ROW -> "Singing_RowYourBoat"
        LONDON -> "Singing_LondonBridge"; YANKEE -> "Singing_YankeeDoodle"
        ODE -> "Singing_OdeToJoy"; BINGO -> "Singing_Bingo"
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
    val notes = song.notes.split(" ")
    for ((i, note) in notes.withIndex()) {
        val parts = note.split(":")
        val duration = 0.23 * (parts.getOrNull(1)?.toInt() ?: 1)
        robot.faceFrame(Mood.HAPPY, if (i % 2 == 0) -0.3f else 0.3f, if (i % 3 == 0) 0.7f else 1f)
        robot.setHead(if (i % 2 == 0) 0.3f else 0.2f)
        if (!settings.getBoolean("muted", false)) robot.speakSamples(singingNote(parts[0].toInt(), duration))
        delay((duration * 1000).toLong() + 45)
    }
    care.apply("CozmoSings")
    describeActivity("Finished ${song.title}")
}
