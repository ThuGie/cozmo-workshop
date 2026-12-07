# Third-party notices

## PyCozmo

The protocol implementation uses the published PyCozmo wire format. The minimized camera JPEG tables come from PyCozmo's camera decoder.

## Vision models

- [YuNet](https://github.com/opencv/opencv_zoo/tree/48b10fa505aeb51fbd127fc60a5c660040e823b7/models/face_detection_yunet), [license](app/src/main/assets/vision/yunet-LICENSE.txt).
- [SFace INT8](https://github.com/opencv/opencv_zoo/tree/48b10fa505aeb51fbd127fc60a5c660040e823b7/models/face_recognition_sface), [license](app/src/main/assets/vision/sface-LICENSE.txt).

## PyCozmo license

The MIT License (MIT)

Copyright (c) 2019-2020

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

## MediaPipe hand landmarks

The app bundles Google's Hand Landmarker model and uses the MediaPipe Tasks Vision Android library under Apache License 2.0. Model source: https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task. Model SHA-256: fbc2a30080c3c557093b5ddfc334698132eb341044ccee322ccf8bcf3607cde1. The license is included at `app/src/main/assets/vision/mediapipe-LICENSE.txt`.

## Functional printed-marker interoperability data

`vision/stock-marker-dictionary.bin` contains compact grayscale functional descriptors derived from the supplied Cozmo 3.6.6 native marker-recognition table. It supports the existing printed cube/charger markers; it does not contain stock audio, face animations or UI artwork. Provenance, hashes, class mappings and geometry evidence are recorded in `docs/reference/marker-dictionary.json`. The marker matcher and application behavior are independently implemented.

## Downloadable KittenTTS 2 Mini voices

Workshop downloads the 82,711,386-byte int8 ONNX model from [KittenML](https://huggingface.co/KittenML/kitten-tts-2-mini/tree/8e89ae2a718ee4bb893c67d67657e520e6112faf) on request. The app includes the Danny (English) and Daan (Dutch) style matrices, the model vocabulary and the model repository's English pronunciation dictionary. KittenML distributes these assets under Apache-2.0. The license is in voice/kitten-LICENSE.txt.

The offline phonemizer uses the Dutch eSpeak lexicon and character-context prediction weights for Dutch and English from [gruut](https://github.com/rhasspy/gruut). The original lexicon and CRF weights were converted to compressed JSON for direct use on Android. The gruut MIT notice is included in voice/gruut-LICENSE.txt. Inference uses the Microsoft ONNX Runtime Android CPU library under the MIT license. The voice download is independent of the personality language model.
