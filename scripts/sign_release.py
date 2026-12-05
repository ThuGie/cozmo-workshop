"""Sign a non-debug release with a private key and the prior APK's signing lineage.

CI supplies WORKSHOP_RELEASE_KEYSTORE, WORKSHOP_RELEASE_PASSWORD,
WORKSHOP_SIGNING_LINEAGE and WORKSHOP_DEBUG_KEYSTORE. Local Windows builds
may instead use the private release-signing.json under LocalAppData.
"""
import json
import os
from pathlib import Path
import subprocess

root=Path(__file__).resolve().parents[1]
env=os.environ.copy()
if not env.get("WORKSHOP_RELEASE_KEYSTORE"):
    config=json.loads((Path(env["LOCALAPPDATA"])/"CozmoWorkshop/signing/release-signing.json").read_text())
    env["WORKSHOP_RELEASE_KEYSTORE"]=config["keystore"]
    env["WORKSHOP_RELEASE_PASSWORD"]=config["password"]
    env["WORKSHOP_SIGNING_LINEAGE"]=config["lineage"]
    env["WORKSHOP_DEBUG_KEYSTORE"]=str(Path(env["LOCALAPPDATA"])/"CozmoWorkshop/signing/workshop-debug.jks")
env["WORKSHOP_PREVIOUS_PASSWORD"]="android"
sdk=Path(env.get("ANDROID_HOME") or Path(env["LOCALAPPDATA"])/"Android/Sdk")
signer=sdk/"build-tools/35.0.0"/("apksigner.bat" if os.name=="nt" else "apksigner")
unsigned=root/"app/build/outputs/apk/release/app-release-unsigned.apk"
output=unsigned.with_name("cozmo-workshop.apk")
subprocess.run([str(signer),"sign","--ks",env["WORKSHOP_DEBUG_KEYSTORE"],
    "--ks-key-alias","androiddebugkey","--ks-pass","env:WORKSHOP_PREVIOUS_PASSWORD",
    "--next-signer","--ks",env["WORKSHOP_RELEASE_KEYSTORE"],"--ks-key-alias","workshop",
    "--ks-pass","env:WORKSHOP_RELEASE_PASSWORD","--lineage",env["WORKSHOP_SIGNING_LINEAGE"],
    "--rotation-min-sdk-version","28","--debuggable-apk-permitted","false",
    "--out",str(output),str(unsigned)],env=env,check=True)
subprocess.run([str(signer),"verify","--verbose","--print-certs",str(output)],env=env,check=True)
print("Signed release:",output)
