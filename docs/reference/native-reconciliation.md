# Native 3.6.6 reconciliation: recognition and useful exploration

## Method and evidence boundary

The supplied ARM64 `libcozmoEngine.so` was imported into Ghidra 11.0.3. Native routines were decompiled, with decisions below checked against ARM64 instruction flow, ELF read-only tables and the supplied behavior configurations. `native-audit.json` indexes 111 selected functions with original virtual addresses, sizes and code hashes. This is a focused audit of the reported failures, not a claim that the whole engine or all original features have been understood. Ghidra produced PIC/call-flow warnings in some routines; raw disassembly and data tables take precedence over questionable reconstructed C types or control flow. Stock decompiled C and recordings are not bundled in the app.

Reproduce the native index with `python scripts/Analyze-Native.py PATH_TO_LIBCOZMOENGINE_SO`. `scripts/DecompileNative.java` accepts the generated TSV and an output directory through Ghidra's headless `-postScript` option. Add the imported program's image base to original ELF virtual addresses. Keep decompilation output outside this repository.

## Confirmed detector differences

| Original evidence | Workshop defect | Implemented correction |
|---|---|---|
| `VisionMarker::ProbeCenters_X` at `0x5faae8` holds X=7149 for the first 32 probes; Y at `0x5fb2e8` advances 7149..25619. | Native dictionary vectors were treated as row-major images. Camera patches were therefore compared with transposed descriptors. | Transpose native vectors at dictionary load. Preserve the existing binary data and make its actual layout explicit in provenance. |
| `VisionMarker::GetProbeValues` at `0x10d123c` averages five nearest-pixel samples. Offsets at `0x5faa70`/`0x5faa7a` are a Q15 center/cross with radius 205. | One interpolated sample per probe; hard binary comparisons discarded grayscale evidence. | Use the five native sample positions, then grayscale comparison. |
| `NearestNeighborLibrary::GetNearestNeighbor` at `0x10c52d0` calls `cv::normalize` with NORM_MINMAX and alpha=255 (literal at `0x51d808`), then `cv::absdiff` and `cv::sum`, divided by probe count. | Otsu/Hamming was used for the final score. | Normalize 0..255 and score mean absolute grayscale error. The coarse shortlist and confidence/margin cutoffs remain Workshop choices, not verified original thresholds. |
| `VisionMarker::Extract` at `0x10d20c4` uses orientation tables `0x6949c8` and `0x695328`. Labels 73..76 map to 0/90/180/270 degrees and native corner permutations. | Canonical cube corners were rotated in the opposite direction. | Correct the native orientation conversion for cube pose estimation. Physical yaw/pose acceptance remains required. |
| Native marker name table identifies types 4..9 as LIGHTCUBEI, 10..15 as LIGHTCUBEJ, and 16..21 as LIGHTCUBEK. | Earlier diagnostic preview showed the first generic/SDK descriptors rather than selecting cube entries. | Do not use that preview as cube acceptance evidence. Marker identity mapping itself remains these native types. |
| Original detector runs marker processing per enabled frame; native code includes connected components and corner refinement. | Largest 50 raw contours could discard small cube faces in clutter before any quad was accepted. | Bound accepted quad candidates rather than the first 50 raw contours; expose candidate, decoded-marker, pose and stable-track counts separately. Exact original connected-component/corner-refinement parity remains open. |

## Confirmed exploration/search differences

Original `Hiking_LookInPlaceForUnknown` uses a memory map, three priority sectors, 30 mm location separation, three previous locations, 180 degrees/s body and 90 degrees/s head profiles. `hiking` scores visiting an interesting edge above looking in place (1.25 versus 1.1); its activity duration/cooldown are 60/15 seconds. `Hiking_VisitInterestingEdge` has bounded edge-approach and observation distances; these establish purposeful travel toward mapped boundaries, not endless circles. Reachability and released timing remain configuration-derived until stock-app observation.

Workshop previously used a 42-second ten-view circle, repeated after a short cooldown. It now remembers examined sectors at each position, checks at most three unexamined directions per search, uses a faster bounded turn profile and short near/far glances, and relocates through exploration before rescanning already examined views. Existing tracked cubes and reliable remembered bearings bypass broad searching. Exploration gets precedence over low-priority stretches and solo songs while cube play, care, people and safety can still take priority. Actual original scoring scales are not directly interchangeable with Workshop's policy scores.

The physical trace also exposed a false motion-completion failure: target head -0.410 rad, stable measured -0.382133 rad, state age 27 ms. The old 0.025 rad tolerance rejected this and abandoned exploration. Completion now permits 0.035 rad while retaining three fresh settled readings. Floor survey poses avoid the lower mechanical limit. Geometry still uses measured head position rather than substituting the requested angle.

## Still not established

Corrected close/distant cube recognition and pose accuracy; meaningful forward exploration and obstacle accuracy; manipulation and game rounds; visual docking; all original reachable activities; complete authored audio/facial choreography; reward/progression rules; speaker listening; and 30-minute Freeplay/locked-screen acceptance remain unresolved. The original host exposure/CLAHE, edge extraction, possible-marker approach and fine tracking paths are present in the native reference and are not yet equivalent in Workshop. A successful build or an in-place scan does not close these gaps. No new tests or simulations were added.

## 0.3.15: captured-frame extraction and exposure correction

Hardware capture `native-live-camera.jpg` contained a close cube but the previous 15-pixel adaptive window split its border into strips. Analysis of that real image found an outer quad with a 31-pixel window. Extraction now combines 15/31/61-pixel windows, deduplicates equivalent quads, and retains bounded candidate processing. These windows are Workshop choices, not verified original parameters.

The original ARM64 `DetectFiducialMarkers` instruction at 0x10b3468 passes 50 to `VisionMarker::Extract`: the maximum mean absolute grayscale error. Matching now uses that cutoff rather than Workshop's previous 33.15 cutoff, compares every template orientation instead of a binary shortlist, and retains the additional identity separation gate and stable-frame pose requirement. The captured frame's closest offline match was approximately 50.19, so the threshold correction alone does not establish recognition.

Host exposure metering now targets median 115 with changes bounded to a factor of 1.8, following reference vision configuration. Exposure/gain remain within 1–67 ms and 0.1–3.984375 respectively; the controller prefers exposure up to 32 ms before increasing gain to limit motion blur. The deadband, sampling grid, cadence and blur preference are deliberate Workshop choices. Protocol 0x57 stays inside transport. A real stationary command at gain 3 / exposure 32 improved the captured image earlier; the new adaptive loop has not yet been physically accepted.

No synthetic session or new tests were added. Compile success does not establish cube localization, manipulation, exploration or original-app parity.
