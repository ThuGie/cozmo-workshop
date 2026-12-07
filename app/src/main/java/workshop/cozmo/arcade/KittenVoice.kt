package workshop.cozmo.arcade

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer

internal object KittenVoice {
    fun model(context: Context)=File(context.filesDir,"kitten-mini-2.onnx")
    private var session: OrtSession?=null
    private var activeLanguage=""
    private lateinit var pronunciation: VoicePronunciation
    private lateinit var styles: ByteArray

    @Synchronized fun render(context: Context,text: String,language: String,mood: Mood): FloatArray {
        val env=OrtEnvironment.getEnvironment()
        val runtime=session ?: OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(2)
            options.setInterOpNumThreads(1)
            env.createSession(model(context).absolutePath,options)
        }.also { session=it }
        if(language!=activeLanguage) {
            pronunciation=VoicePronunciation(context,language)
            styles=context.assets.open("voice/$language.styles").use { it.readBytes() }
            activeLanguage=language
        }
        val ids=pronunciation.tokens(text)
        val row=(ids.size-1).coerceIn(0,styles.size/1024-1)
        val style=ByteBuffer.wrap(styles,row*1024,1024).slice().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
        val pace=when(mood) { Mood.SAD,Mood.SLEEPY -> .93f;Mood.EXCITED -> 1.13f;else -> 1.05f }
        OnnxTensor.createTensor(env,LongBuffer.wrap(ids),longArrayOf(1,ids.size.toLong())).use { tokens ->
            OnnxTensor.createTensor(env,style,longArrayOf(1,256)).use { voice ->
                OnnxTensor.createTensor(env,FloatBuffer.wrap(floatArrayOf(pace)),longArrayOf(1)).use { speed ->
                    runtime.run(mapOf("input_ids" to tokens,"style" to voice,"speed" to speed)).use { output ->
                        val buffer=(output.get("waveform").orElseThrow() as OnnxTensor).floatBuffer
                        return FloatArray(buffer.remaining()).also { buffer.get(it) }
                    }
                }
            }
        }
    }

    fun robotFrames(samples: FloatArray): List<ByteArray> {
        val size=(samples.size.toLong()*22050/24000).coerceAtMost(22050*16).toInt()
        val pcm=IntArray(size) { i ->
            val at=i*24000L
            val index=(at/22050).toInt()
            val f=(at%22050)/22050f
            val sample=samples[index]*(1-f)+samples[(index+1).coerceAtMost(samples.lastIndex)]*f
            (sample.coerceIn(-1f,1f)*32767).toInt()
        }
        return packLeveledSpeech(pcm,targetRms=6500.0,raiseOnly=false)
    }
}
