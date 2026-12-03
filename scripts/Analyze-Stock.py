"""Read-only package analysis; exports metadata, never stock media or source text."""

import argparse, csv, hashlib, io, json, re, struct, zipfile

from pathlib import Path



def analyze(package, output):

    outer = zipfile.ZipFile(package)

    obb_name = next(n for n in outer.namelist() if n.endswith(".obb"))

    obb = zipfile.ZipFile(io.BytesIO(outer.read(obb_name)))

    def select_fields(value, pattern, path=""):
        found = {}
        if isinstance(value, dict):
            for k, v in value.items():
                full = f"{path}.{k}" if path else k
                if re.search(pattern, k, re.I): found[full] = v
                elif isinstance(v, (dict, list)): found.update(select_fields(v, pattern, full))
        elif isinstance(value, list):
            for i, v in enumerate(value): found.update(select_fields(v, pattern, f"{path}[{i}]"))
        return found
    rows = []

    for name in sorted(obb.namelist()):

        if not ("/behaviorSystem/" in name or "/emotionevents/" in name or name.endswith("mood_config.json")) or not name.endswith(".json"):

            continue

        text = obb.read(name).decode("utf-8-sig")

        # JSON-with-comments: retain string literals while stripping comments.

        clean = re.sub(r'("(?:\\.|[^"\\])*")|//[^\n]*|/\*.*?\*/', lambda m: m.group(1) or "", text, flags=re.S)

        try: config = json.loads(clean)

        except ValueError: config = {"parseStatus": "requires manual review"}

        rows.append({"id": Path(name).stem, "source": name,

          "sha256": hashlib.sha256(obb.read(name)).hexdigest(),

          "evidence": "configuration-derived", "reachable": "unknown",

          "parameters": config, "workshop": "See feature-matrix.md for subsystem comparison", "physicalVerification": "pending",
          "analysis": {field: select_fields(config, pattern) or "unknown" for field, pattern in {
            "triggers": "trigger|event|activation", "prerequisites": "condition|require|allow|enable",
            "priorities": "priority|score|weight", "timing": "duration|time|delay|timeout",
            "cooldowns": "cooldown|repetition", "variations": "random|probab|variant",
            "interruptions": "interrupt|cancel|end|exit", "recovery": "retry|fail|abort|recover",
            "movement": "drive|turn|head|lift|motion|speed|angle", "expression": "anim|mood|face",
            "sound": "audio|sound|voice|speak", "persistence": "save|persist|remember",
            "sensors": "vision|cube|object|face|cliff|pickup|charger"}.items()}})

    output.mkdir(parents=True, exist_ok=True)

    groups = []

    tracks = ["lift", "eyes", "head", "audio", "backpack", "face", "event", "body", "recordHeading", "turn"]

    animations = []

    def field(buf, table, index):

        vt = table - struct.unpack_from("<i", buf, table)[0]

        length = struct.unpack_from("<H", buf, vt)[0]

        return table + struct.unpack_from("<H", buf, vt + 4 + 2 * index)[0] if 4 + 2 * index < length and struct.unpack_from("<H", buf, vt + 4 + 2 * index)[0] else None

    def target(buf, pos): return pos + struct.unpack_from("<I", buf, pos)[0]

    def vector(buf, pos):

        if pos is None: return []

        at = target(buf, pos); count = struct.unpack_from("<I", buf, at)[0]

        return [target(buf, at + 4 + i * 4) for i in range(count)]

    for name in sorted(obb.namelist()):

        if "/animationGroups/" in name and name.endswith(".json"):

            raw = obb.read(name).decode("utf-8-sig")

            raw = re.sub(r'(\"(?:\\.|[^\"\\])*\")|//[^\n]*|/\*.*?\*/', lambda m: m.group(1) or "", raw, flags=re.S)

            try:

                group = json.loads(raw)

                groups.append({"source": name, "id": Path(name).stem, "variants": group.get("Animations", []), "evidence": "configuration-derived", "reachable": "unknown"})

            except ValueError: groups.append({"source": name, "parseStatus": "manual review required"})

        if "/assets/animations/" in name and name.endswith(".bin"):

            buf = obb.read(name)

            try:

                root = struct.unpack_from("<I", buf)[0]

                for clip in vector(buf, field(buf, root, 0)):

                    text_at = target(buf, field(buf, clip, 0)); length = struct.unpack_from("<I", buf, text_at)[0]

                    keyframes = target(buf, field(buf, clip, 1))

                    row = {"source": name, "id": buf[text_at+4:text_at+4+length].decode(), "tracks": {}}

                    for i, track in enumerate(tracks):

                        events = []

                        for frame in vector(buf, field(buf, keyframes, i)):

                            at = field(buf, frame, 0); trigger = struct.unpack_from("<I", buf, at)[0] if at else 0

                            entry = {"atMs": trigger}

                            if i in (0,2,4,7,9):

                                duration = field(buf, frame, 1)

                                entry["durationMs"] = struct.unpack_from("<I", buf, duration)[0] if duration else 0

                            if track == "audio":

                                audio = field(buf, frame, 1)

                                if audio:

                                    a = target(buf, audio); n = struct.unpack_from("<I", buf, a)[0]

                                    entry["events"] = list(struct.unpack_from("<" + "q"*n, buf, a+4))

                            events.append(entry)

                        if events: row["tracks"][track] = events

                    animations.append(row)

            except (ValueError, struct.error, TypeError, UnicodeDecodeError, IndexError):

                animations.append({"source": name, "parseStatus": "manual review required"})

    (output / "reaction-catalog.json").write_text(json.dumps({"evidence": "configuration-derived", "groups": groups, "timelines": animations}, indent=2), encoding="utf-8")

    audio_name = next(n for n in obb.namelist() if n.endswith("/AudioAssets.zip"))

    audio = zipfile.ZipFile(io.BytesIO(obb.read(audio_name)))

    audio_rows = []

    for name in audio.namelist():

        if not name.lower().endswith(".wem"): continue

        buf = audio.read(name); sample_rate = None; samples = None; at = 12

        while at + 8 <= len(buf):

            tag = buf[at:at+4]; size = struct.unpack_from("<I", buf, at+4)[0]; data = at + 8

            if data + size > len(buf): break

            if tag == b"fmt " and size >= 8: sample_rate = struct.unpack_from("<I", buf, data+4)[0]

            if tag == b"vorb" and size >= 4: samples = struct.unpack_from("<I", buf, data)[0]

            at = data + size + size % 2

        audio_rows.append({"id": Path(name).stem, "sampleRate": sample_rate, "durationSeconds": samples/sample_rate if samples and sample_rate else None})

    (output / "audio-catalog.json").write_text(json.dumps({"evidence": "container-derived", "recordings": audio_rows, "banks": [n for n in audio.namelist() if n.lower().endswith(".bnk")], "note": "Null durations require codec decoding; no original audio is distributed."}, indent=2), encoding="utf-8")

    (output / "stock-catalog.json").write_text(json.dumps({"package": str(package.name),

      "packageSha256": hashlib.file_digest(open(package, "rb"), "sha256").hexdigest(),

      "scope": "Reference metadata only; presence does not establish released-app reachability.",

      "entries": rows}, indent=2), encoding="utf-8")

    with (output / "stock-index.csv").open("w", newline="", encoding="utf-8") as f:

        writer = csv.DictWriter(f, fieldnames=["id", "source", "sha256", "evidence", "reachable", "workshop", "physicalVerification"])

        writer.writeheader()

        for row in rows: writer.writerow({k: row[k] for k in writer.fieldnames})

    print(f"Indexed {len(rows)} reference configurations; no media extracted")



if __name__ == "__main__":

    p = argparse.ArgumentParser()

    p.add_argument("package", type=Path)

    p.add_argument("--output", type=Path, default=Path("docs/reference"))

    args = p.parse_args()

    analyze(args.package, args.output)

