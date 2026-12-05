# Downloadable personality setup

Advanced settings > Set up personality opens Companion. Its setup section offers a direct download or manual `.litertlm` import. The default download is Qwen2.5 1.5B Instruct, a model explicitly listed by the existing LiteRT-LM 0.8.0 runtime. It is an ungated Apache-2.0 model and does not require an account or API key. Model source and license are linked in the app.

The 1,597,922,856-byte file is pinned to Hugging Face revision `60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b`, SHA-256 `c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e`. The provider endpoint was checked and returned model bytes; a complete phone download/inference session has not yet been observed.

Android DownloadManager owns the transfer and notification. The app persists its download ID and reconnects to queued, partial or completed transfers after process restart. Wi-Fi only is the default; mobile data requires the user to select it before starting. Cozmo's local Wi-Fi has no internet, so setup explains using normal internet Wi-Fi first. Android automatically handles transient transfer retries; failed/cancelled downloads have an explicit Retry action. Cancel removes only the owned transfer and temporary model file. Native compatibility checking is a separate final installation phase.

Setup shows size, actual progress, waiting/error states and readiness. It checks for approximately 3.3 GB of free storage because download and installation files coexist, and recommends at least 6 GB RAM. This recommendation is not a guarantee of inference speed or device compatibility.

Installation copies into a temporary internal file, verifies the LiteRT-LM header and SHA-256, syncs it to storage and initializes a temporary engine before replacing the installed file. A failed check preserves the previous model file. Successful downloads load the installed model for offline replies. Manual imports use the same compatibility check without an expected provider checksum. No network access is needed for inference, and the behavior engine still operates without any model. Offline TTS voice availability is explained separately.

Sources: https://raw.githubusercontent.com/google-ai-edge/LiteRT-LM/v0.8.0/README.md and https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct

## Verification

The signed non-debug release compiled successfully. The native setup UI was inspected in the Android emulator. A real provider download progressed from 70 MB to 230 MB across force-stop/reopen, reconnecting to its persisted DownloadManager ID. Cancel showed the cancelled state and Retry. The check was stopped before the full 1.6 GB download, so model initialization, complete integrity verification and inference remain unobserved on the target phone. No tests or simulated model transfers were added.
