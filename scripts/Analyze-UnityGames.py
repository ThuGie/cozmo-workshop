"""Extract numerical game configuration from the user's stock OBB (requires UnityPy).

No app code, recordings, artwork or robot session is generated.
Usage: python Analyze-UnityGames.py stock.obb output.json
"""
import json
import sys
import zipfile
from pathlib import Path
import UnityPy

names = {"MemoryMatchGameChallenge_Config", "SpeedTapGameChallenge_Config", "CubePounceGame_Config"}
fields = {"_SkillConfig", "DifficultySettings", "TimeBetweenBeat_Sec", "CozmoGuessCubeCorrectPercentagePerSkill"}
with zipfile.ZipFile(sys.argv[1]) as archive:
    environment = UnityPy.load(archive.read("assets/AssetBundles/minigame_metadata"))
    result = {}
    for obj in environment.objects:
        if obj.type.name != "MonoBehaviour":
            continue
        data = obj.read_typetree()
        name = data.get("m_Name")
        if name in names:
            result[name] = {key: value for key, value in data.items()
                            if not key.startswith("m_") and (isinstance(value, (int, float)) or key in fields)}
    if set(result) != names:
        raise RuntimeError("Not all reference game configurations were found")
Path(sys.argv[2]).write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8", newline="\n")
print("Extracted:", ", ".join(sorted(result)))
