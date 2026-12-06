# Freeplay in Android 3.6.6

## What happens when Cozmo is put down

The Freeplay parent requests Socialize when a face is present, including when a cube is also visible. A cube alone requests PlayAlone. Neither requests Hiking. These are configuration-derived choices following placement. Ordinary selection also considers activity eligibility, needs, priority, mood, repetition and cooldowns.

## Parent priorities

Source: `config/engine/behaviorSystem/activities_config.json`, Freeplay entry. The separate `behavior_system_config.json` lists the seven ordinary activities in the same order. Equal priority does not establish a tie-break.

| Priority | Activity IDs |
|---:|---|
| 0 | SparksFireTruckAlarm, SparksRollBlock, SparksStackBlock, SparksPeekABoo, SparksPounceOnMotion, SparksPopAWheelie, SparksKnockOverCubes, SparksPickUpCube, SparksWorkout, SparksBuildPyramid, SparksFistBump, SparksGatherCubes, SparksTrackLaser, SparksCozmoSings |
| 1 | NeedsSevereLowRepair |
| 2 | NeedsSevereLowEnergy |
| 3 | NeedsSevereLowPlayGetIn |
| 10 | PutDownDispatch |
| 11 | Socialize |
| 12 | Singing |
| 13 | PlayWithHumans |
| 14 | BuildPyramid |
| 15 | PlayAlone |
| 16 | Hiking |
| 17 | NothingToDo |

## BuildPyramid

Source: `activities/freeplay/buildPyramid.json`.

| Rule | Configured value |
|---|---|
| activityType | "BuildPyramid" |
| needsActionID | "PyramidCompleted" |
| activityStrategy | {"type":"Pyramid","activityCanEndDurationSecs":5.0,"activityShouldEndDurationSecs":300.0,"cooldownBaseSecs":300.0} |
| setupChooser | {"type":"StrictPriority","behaviors":["DriveOffCharger","KnockOverCubes","PyramidPutDownBlock","SparksLookInPlace"]} |
| buildChooser | {"type":"StrictPriority","behaviors":["DriveOffCharger","KnockOverCubes","RespondToPyramidBase","SparksPickupSingleCubeForPyramid","SparksLookInPlace"]} |

### interludeBehaviorChooser (StrictPriority)

| Behavior or chooser rule | Score or order |
|---|---|
| EarnedSparks | 1 |
| Needs_SevereLowPlayBored | 2 |
| Needs_SevereLowPlayRequest | 3 |
| Needs_MildLowRepairRequest | 4 |
| Needs_MildLowEnergyRequest | 5 |
| Needs_MildLowPlayRequest | 6 |

## Hiking

Source: `activities/freeplay/hiking.json`.

| Rule | Configured value |
|---|---|
| activityType | "BehaviorsOnly" |
| driveStartAnimTrigger | "HikingDrivingStart" |
| driveLoopAnimTrigger | "HikingDrivingLoop" |
| driveEndAnimTrigger | "HikingDrivingEnd" |
| infoAnalyzerProcess | "CalculateInterestingRegions" |
| activityStrategy | {"type":"Simple","activityShouldEndDurationSecs":60.0,"cooldownBaseSecs":15.0} |

### behaviorChooser (Scoring)

| Behavior or chooser rule | Score or order |
|---|---|
| ReactToObstacle | {"flatScore":30} |
| KnockOverCubes | {"flatScore":20} |
| Hiking_DriveOffCharger | {"flatScore":10.0} |
| Hiking_FirstLookIntro | {"flatScore":9.0} |
| Hiking_FirstLookWakeUp | {"flatScore":9.0} |
| Hiking_RollCube | {"flatScore":8.5} |
| Hiking_ThinkAboutBeacons | {"flatScore":8.0} |
| Hiking_BringCubeToBeacon | {"flatScore":4.0} |
| Hiking_PounceOnMotion | {"flatScore":3.1,"boredomMultiplier":0.0,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":10.0,"y":0.0},{"x":60.0,"y":1.0}]}} |
| Hiking_VisitInterestingEdge | {"flatScore":1.25,"runningPenalty":{"nodes":[{"x":0.0,"y":2.0}]}} |
| Hiking_LookInPlaceForUnknown | {"flatScore":1.1} |
| PutDownBlock | {"flatScore":0.1} |
| scoreBonusForCurrentBehavior | {"nodes":[{"x":0.0,"y":1.0}]} |

### interludeBehaviorChooser (StrictPriority)

| Behavior or chooser rule | Score or order |
|---|---|
| EarnedSparks | 1 |
| Needs_SevereLowPlayBored | 2 |
| Needs_SevereLowPlayRequest | 3 |
| Needs_MildLowRepairRequest | 4 |
| Needs_MildLowEnergyRequest | 5 |
| Needs_MildLowPlayRequest | 6 |

## NeedsSevereLowEnergy

Source: `activities/freeplay/needsSevereLowEnergy.json`.

| Rule | Configured value |
|---|---|
| activityType | "NeedsExpression" |
| activityStrategy | {"type":"Needs","wantsToRunStrategyConfig":{"strategyType":"InNeedsBracket","need":"Energy","needBracket":"Critical"},"higherPriorityStrategyConfig":{"strategyType":"InNeedsBracket","need":"Repair","needBracket":"Critical"},"activityShouldEndDurationSecs":-1.0} |

### behaviorChooser (StrictPriority)

| Behavior or chooser rule | Score or order |
|---|---|
| DriveOffCharger | 1 |
| PutDownBlock | 2 |
| Needs_SevereLowEnergyGetIn | 3 |
| Needs_SevereLowEnergyState | 4 |
| Needs_Wait | 5 |

## NeedsSevereLowPlayGetIn

Source: `activities/freeplay/needsSevereLowPlayGetIn.json`.

| Rule | Configured value |
|---|---|
| activityType | "NeedsExpression" |
| activityStrategy | {"type":"SevereNeedTransition","wantsToRunStrategyConfig":{"strategyType":"ExpressNeedsTransition","need":"Play"},"activityShouldEndDurationSecs":0.01} |

### behaviorChooser (StrictPriority)

| Behavior or chooser rule | Score or order |
|---|---|
| DriveOffCharger | 1 |
| PutDownBlock | 2 |
| Needs_SevereLowPlayGetIn | 3 |

## NeedsSevereLowRepair

Source: `activities/freeplay/needsSevereLowRepair.json`.

| Rule | Configured value |
|---|---|
| activityType | "NeedsExpression" |
| activityStrategy | {"type":"Needs","wantsToRunStrategyConfig":{"strategyType":"InNeedsBracket","need":"Repair","needBracket":"Critical"},"activityShouldEndDurationSecs":-1.0} |

### behaviorChooser (StrictPriority)

| Behavior or chooser rule | Score or order |
|---|---|
| DriveOffCharger | 1 |
| PutDownBlock | 2 |
| Needs_SevereLowRepairGetIn | 3 |
| Needs_SevereLowRepairState | 4 |
| Needs_Wait | 5 |

## NothingToDo

Source: `activities/freeplay/nothingToDo.json`.

| Rule | Configured value |
|---|---|
| activityType | "BehaviorsOnly" |
| activityStrategy | {"type":"Simple","activityShouldEndDurationSecs":1.0,"maxTimeWithoutInteractionSecs":0.0} |

### behaviorChooser (Scoring)

| Behavior or chooser rule | Score or order |
|---|---|
| DriveOffCharger | {"flatScore":1000} |
| ReactToObstacle | {"flatScore":30} |
| KnockOverCubes | {"flatScore":20} |
| PutDownBlockNothingToDo | {"flatScore":1.1} |
| NothingToDo_Idle | {"flatScore":1.0} |
| NothingToDo_BoredAnim | {"flatScore":1.0,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.5},{"x":9.0,"y":1.0}]}} |

### interludeBehaviorChooser (StrictPriority)

| Behavior or chooser rule | Score or order |
|---|---|
| EarnedSparks | 1 |
| Needs_SevereLowPlayBored | 2 |
| Needs_SevereLowPlayRequest | 3 |
| Needs_MildLowRepairRequest | 4 |
| Needs_MildLowEnergyRequest | 5 |
| Needs_MildLowPlayRequest | 6 |

## PlayAlone

Source: `activities/freeplay/playAlone.json`.

| Rule | Configured value |
|---|---|
| activityType | "BehaviorsOnly" |
| activityStrategy | {"type":"Simple","activityShouldEndDurationSecs":25.0,"cooldownBaseSecs":30.0} |

### behaviorChooser (Scoring)

| Behavior or chooser rule | Score or order |
|---|---|
| DriveOffCharger | {"flatScore":1000} |
| ReactToObstacle | {"flatScore":30} |
| KnockOverCubes | {"flatScore":20} |
| GuardDog | {"flatScore":1.0,"repetitionPenalty":{"nodes":[{"x":300.0,"y":0.0},{"x":900.0,"y":1.0}]}} |
| RollBlockOnSide | {"flatScore":1.0} |
| StackBlocks | {"flatScore":0.8,"repetitionPenalty":{"nodes":[{"x":5.0,"y":0.0},{"x":30.0,"y":0.5},{"x":100.0,"y":1.0}]}} |
| CubeLiftWorkout | {"flatScore":0.8,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":300.0,"y":0.0},{"x":400.0,"y":0.3},{"x":430.0,"y":1.0}]}} |
| PopAWheelie | {"flatScore":0.8,"repetitionPenalty":{"nodes":[{"x":5.0,"y":0.0},{"x":30.0,"y":0.5},{"x":100.0,"y":1.0}]}} |
| SparksFireTruckAlarm | {"flatScore":0.1,"repetitionPenalty":{"nodes":[{"x":5.0,"y":0.0},{"x":30.0,"y":0.5},{"x":100.0,"y":1.0}]}} |
| PutDownBlock | {"flatScore":0.1} |

### interludeBehaviorChooser (StrictPriority)

| Behavior or chooser rule | Score or order |
|---|---|
| EarnedSparks | 1 |
| Needs_SevereLowPlayBored | 2 |
| Needs_SevereLowPlayRequest | 3 |
| Needs_MildLowRepairRequest | 4 |
| Needs_MildLowEnergyRequest | 5 |
| Needs_MildLowPlayRequest | 6 |

## PlayWithHumans

Source: `activities/freeplay/playWithHumans.json`.

| Rule | Configured value |
|---|---|
| activityType | "BehaviorsOnly" |
| activityStrategy | {"type":"PlayWithHumans","cooldownBaseSecs":30.0,"cooldownRejectionBaseSecs":120.0,"cooldownRejectionExponent":1.3} |

### behaviorChooser (Scoring)

| Behavior or chooser rule | Score or order |
|---|---|
| DriveOffCharger | {"flatScore":1000} |
| KnockOverCubes | {"flatScore":20} |
| RollBlockOnSideLowScore | {"flatScore":7} |
| Bouncer | {"flatScore":1.0,"repetitionPenalty":{"nodes":[{"x":5.0,"y":0.0},{"x":600.0,"y":0.5},{"x":900.0,"y":1.0}]}} |
| RequestCozmoPerforms | {"flatScore":1.0,"repetitionPenalty":{"nodes":[{"x":5.0,"y":0.0},{"x":10.0,"y":0.1},{"x":20.0,"y":1.0}]}} |
| RequestDroneMode | {"flatScore":1.0,"repetitionPenalty":{"nodes":[{"x":5.0,"y":0.0},{"x":10.0,"y":0.1},{"x":20.0,"y":1.0}]}} |
| RequestSpeedTap | {"flatScore":1.0,"repetitionPenalty":{"nodes":[{"x":5.0,"y":0.0},{"x":10.0,"y":0.1},{"x":20.0,"y":1.0}]}} |
| RequestMemoryMatch | {"flatScore":1.0,"repetitionPenalty":{"nodes":[{"x":5.0,"y":0.0},{"x":10.0,"y":0.1},{"x":20.0,"y":1.0}]}} |
| RequestKeepAway | {"flatScore":1.0,"repetitionPenalty":{"nodes":[{"x":5.0,"y":0.0},{"x":10.0,"y":0.1},{"x":20.0,"y":1.0}]}} |
| PutDownBlock | {"flatScore":0.1} |

### interludeBehaviorChooser (StrictPriority)

| Behavior or chooser rule | Score or order |
|---|---|
| EarnedSparks | 1 |
| Needs_SevereLowPlayBored | 2 |
| Needs_SevereLowPlayRequest | 3 |
| Needs_MildLowRepairRequest | 4 |
| Needs_MildLowEnergyRequest | 5 |
| Needs_MildLowPlayRequest | 6 |

## Singing

Source: `activities/freeplay/singing.json`.

| Rule | Configured value |
|---|---|
| activityType | "BehaviorsOnly" |
| activityStrategy | {"type":"NeedBasedCooldown","featureGate":"Singing","activityCanEndDurationSecs":5.0,"activityShouldEndDurationSecs":5.0,"cooldownBaseSecs":600.0,"cooldownRandomnessSecs":600.0,"startInCooldown":true,"needId":"Play","needCooldownGraph":{"nodes":[{"x":0.0,"y":1500.0},{"x":0.2,"y":1200.0},{"x":0.8,"y":900.0},{"x":1.0,"y":600.0}]},"needCooldownRandomnessGraph":{"nodes":[{"x":0.0,"y":900.0},{"x":0.2,"y":900.0},{"x":0.8,"y":900.0},{"x":1.0,"y":900.0}]}} |

### behaviorChooser (Scoring)

| Behavior or chooser rule | Score or order |
|---|---|
| Singing_AbaDaba | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_BeautifulDreamer | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_Beethovens5th | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_Bingo | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_BuffaloGals | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_CanCan1 | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_CanCan2 | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_DannyBoy | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_EntryOfTheGladiators | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_FarmerInTheDell | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_FrereJacques | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_ItsyBitsySpider | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_LaPaloma | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_LondonBridge | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_MaryHadALittleLamb | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_MountainKing | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_MuffinMan | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_MulberryBush | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_MussIDenn | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_OdeToJoy | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_PachebelCanon | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_PopGoesTheWeasel | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_RowYourBoat | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_Sakura | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_SilveryMoon | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_TakeMeOutToTheBallgame | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_TaRaRaBoom | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_TisketTasket | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_Toccata | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_TwinkleTwinkle | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_VivaldiSpring | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_WaterMusic | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_WildAboutHarry | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_WilliamTell | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_YankeeDoodle | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |
| Singing_YellowRose | {"flatScore":100,"repetitionPenalty":{"nodes":[{"x":0.0,"y":0.0},{"x":20000.0,"y":1.0}]}} |

### interludeBehaviorChooser (StrictPriority)

| Behavior or chooser rule | Score or order |
|---|---|
| EarnedSparks | 1 |

## Socialize

Source: `activities/freeplay/socialize.json`.

| Rule | Configured value |
|---|---|
| activityType | "Socialize" |
| activityStrategy | {"type":"Simple","activityCanEndDurationSecs":5.0,"activityShouldEndDurationSecs":300.0,"cooldownBaseSecs":30.0,"requiredMinStartMoodScore":0.5,"startMoodScorer":[{"emotionType":"Social","scoreGraph":{"nodes":[{"x":-1.0,"y":1.0},{"x":0.3,"y":1.0},{"x":0.3,"y":0.0},{"x":1.0,"y":0.0}]},"trackDelta":false}]} |
| maxNumFindFacesSearchIterations | 2 |
| requiredObjectives | [{"objective":"PouncedAndCaught","behaviorID":"PounceOnMotion_Socialize","ignoreIfLocked":"PounceOnMotionAction","probabilityToRequireObjective":0.5,"randomCompletionsNeededMin":1,"randomCompletionsNeededMax":3},{"objective":"PeekABooComplete","behaviorID":"FPPeekABoo","probabilityToRequireObjective":0.8,"ignoreIfLocked":"PeekABoo"}] |

### behaviorChooser (Scoring)

| Behavior or chooser rule | Score or order |
|---|---|
| DriveOffCharger | {"flatScore":1000} |
| ReactToObstacle | {"flatScore":30} |
| KnockOverCubes | {"flatScore":20} |
| RollBlockOnSide | {"flatScore":1.0} |
| PutDownBlock | {"flatScore":0.1} |
| PounceOnMotion_Socialize | {"flatScore":0.0} |
| FPPeekABoo | {"flatScore":0.0} |

### interludeBehaviorChooser (StrictPriority)

| Behavior or chooser rule | Score or order |
|---|---|
| EarnedSparks | 1 |
| Needs_SevereLowPlayBored | 2 |
| Needs_SevereLowPlayRequest | 3 |
| Needs_MildLowRepairRequest | 4 |
| Needs_MildLowEnergyRequest | 5 |
| Needs_MildLowPlayRequest | 6 |

## Reaction interrupts

Source: `reactionTrigger_behavior_map.json`. Expiry, chance, sensor filters and restart flags below are recorded only where explicitly configured.

| Trigger | Behavior | Conditions and strategy |
|---|---|---|
| FacePositionUpdated | AcknowledgeFace | {} |
| FistBump | FistBump | {"behaviorObjectiveTriggerParams":[{"behaviorObjective":"StackedBlock","triggerCooldownTime_s":180.0,"triggerProbability":0.2,"triggerExpiration_s":3.0},{"behaviorObjective":"BuiltPyramid","triggerCooldownTime_s":180.0,"triggerProbability":0.5,"triggerExpiration_s":3.0},{"behaviorObjective":"InteractedWithFace","triggerCooldownTime_s":300.0,"triggerProbability":0.75,"triggerExpiration_s":3.0},{"behaviorObjective":"PeekABooSuccess","triggerCooldownTime_s":300.0,"triggerProbability":0.2,"triggerExpiration_s":3.0},{"behaviorObjective":"PerformedStrongWorkout","triggerCooldownTime_s":180.0,"triggerProbability":0.5,"triggerExpiration_s":3.0},{"behaviorObjective":"PoppedWheelie","triggerCooldownTime_s":180.0,"triggerProbability":0.2,"triggerExpiration_s":6.0}]} |
| Hiccup | Hiccup | {"hiccupParams":{"minHiccupOccurrenceFrequency_s":300,"maxHiccupOccurrenceFrequency_s":3300,"minNumberOfHiccupsToDo":5,"maxNumberOfHiccupsToDo":10,"minHiccupSpacing_ms":4500,"maxHiccupSpacing_ms":8000,"hiccupsWontOccurAfterBeingCuredTime_s":600,"hiccupsUnlockId":"DroneModeGame"}} |
| ObjectPositionUpdated | AcknowledgeObject | {} |
| CliffDetected | ReactToCliff | {"genericStrategyParams":{"shouldResumeLast":true,"debugStrategyName":"Trigger Strategy React To Cliff"}} |
| CubeMoved | ReactToCubeMoved | {} |
| Frustration | ReactToFrustrationMinor | {"frustrationParams":{"maxConfidence":-0.6,"cooldownTime_s":60.0}} |
| Frustration | ReactToFrustrationMajor | {"frustrationParams":{"maxConfidence":-0.9}} |
| MotorCalibration | ReactToMotorCalibration | {"genericStrategyParams":{"shouldResumeLast":true,"debugStrategyName":"Trigger Strategy Motor Calibration"}} |
| NoPreDockPoses | RamIntoBlock | {} |
| PlacedOnCharger | ReactToOnCharger | {"wantsToRunStrategyConfig":{"strategyType":"PlacedOnCharger"}} |
| PetInitialDetection | ReactToPet | {} |
| RobotFalling | ReactToImpact | {"genericStrategyParams":{"shouldResumeLast":false,"debugStrategyName":"Trigger Strategy Falling"}} |
| RobotPickedUp | ReactToPickup | {"genericStrategyParams":{"shouldResumeLast":false,"debugStrategyName":"Trigger Strategy Pickup"}} |
| RobotPlacedOnSlope | ReactToPlacedOnSlope | {"wantsToRunStrategyConfig":{"strategyType":"RobotPlacedOnSlope"}} |
| ReturnedToTreads | ReactToReturnedToTreads | {"genericStrategyParams":{"shouldResumeLast":false,"debugStrategyName":"Trigger Strategy Returned to Treads"}} |
| RobotOnBack | ReactToRobotOnBack | {"genericStrategyParams":{"shouldResumeLast":false,"debugStrategyName":"Trigger Strategy Robot On Back"}} |
| RobotOnFace | ReactToRobotOnFace | {"genericStrategyParams":{"shouldResumeLast":false,"debugStrategyName":"Trigger Strategy Robot On Face"}} |
| RobotOnSide | ReactToRobotOnSide | {"genericStrategyParams":{"shouldResumeLast":false,"debugStrategyName":"Trigger Strategy Robot On Side"}} |
| RobotShaken | ReactToRobotShaken | {"wantsToRunStrategyConfig":{"strategyType":"RobotShaken"}} |
| Sparked | ReactToSparked | {} |
| UnexpectedMovement | ReactToUnexpectedMovement | {"genericStrategyParams":{"shouldResumeLast":true,"debugStrategyName":"Trigger Strategy Unexpected Movement"}} |

## Freeplay behavior configurations

Entries identify the native behavior class and the parameters supplied to it. An omitted setting can be implemented inside the native class.

| Source under behaviors/freeplay | ID and class | Parameters and references |
|---|---|---|
| EarnedSparks.json | EarnedSparks / EarnedSparks | {} |
| FPpeekAboo.json | FPPeekABoo / PeekABoo | {"needsActionID":"PeekAboo","requiredUnlockId":"PeekABoo","minTimesPeekBeforeQuit":1,"maxTimesPeekBeforeQuit":3,"noUserInteractionTimeout_numIdles":3,"numReRequestsPerTimeout":2,"maxTimeOldestFaceToConsider_Sec":10,"requireFaceConfirmBeforeRequest":false,"minCooldown_Sec":300,"playGetIn":true} |
| NothingToDo_BoredAnim.json | NothingToDo_BoredAnim / PlayAnim | {"animTriggers":["NothingToDoBoredIntro","NothingToDoBoredEvent","NothingToDoBoredOutro"]} |
| NothingToDo_Idle.json | NothingToDo_Idle / PlayAnim | {"animTriggers":["NothingToDoBoredIdle"]} |
| buildPyramid/buildPyramid.json | BuildPyramid / BuildPyramid | {"requiredUnlockId":"BuildPyramid"} |
| buildPyramid/buildPyramidBase.json | BuildPyramidBase / BuildPyramidBase | {"requiredUnlockId":"BuildPyramid"} |
| buildPyramid/pyramidPutDownBlock.json | PyramidPutDownBlock / PutDownBlock | {} |
| buildPyramid/pyramidRespondPossiblyRoll.json | PyramidRespondPossiblyRoll / RespondPossiblyRoll | {} |
| buildPyramid/pyramidThankYou.json | PyramidThankYou / PyramidThankYou | {"requiredUnlockId":"BuildPyramid"} |
| buildPyramid/respondToPyramidBase.json | RespondToPyramidBase / OnConfigSeen | {"requiredUnlockId":"BuildPyramid","configTriggers":["PyramidBase"],"animTriggers":["BuildPyramidReactToBase"]} |
| cantHandleTallStack.json | CantHandleTallStack / CantHandleTallStack | {"minimumStackHeight":3,"lookingInitialWait_s":1.0,"lookingDownWait_s":1.0,"lookingUpWait_s":1.0,"minBlockMovedThreshold_mm":20.0} |
| cubeLiftWorkout.json | CubeLiftWorkout / CubeLiftWorkout | {"needsActionID":"Workout","requiredUnlockId":"Workout","considerThisHasRunForBehaviorObjective":"PerformedWorkout"} |
| driveOffCharger.json | DriveOffCharger / DriveOffCharger | {"extraDistanceToDrive_mm":60.0} |
| findFaces_socialize.json | FindFaces_socialize / FindFaces | {"executableBehaviorType":"FindFaces","maxFaceAgeToLook_ms":180000,"params":{"behavior_ShouldResetTurnDirection":true,"behavior_ResetBodyFacingOnStart":true,"behavior_ShouldLowerLift":true,"behavior_CanCarryCube":false,"behavior_DistanceFromRecentLocationMin_mm":100.0,"behavior_RecentLocationsMax":0,"behavior_AngleOfFocus_deg":30.0,"behavior_NumberOfScansBeforeStop":0,"sx_BodyTurnSpeed_degPerSec":150.0,"sxt_HeadTurnSpeed_degPerSec":60.0,"sxh_HeadTurnSpeed_degPerSec":90.0,"s0_MainTurnCWChance":0.5,"s1_BodyAngleRangeMin_deg":10.0,"s1_BodyAngleRangeMax_deg":15.0,"s1_HeadAngleRangeMin_deg":25.0,"s1_HeadAngleRangeMax_deg":42.0,"s2_WaitMin_sec":0.0,"s2_WaitMax_sec":0.0,"s2_WaitAnimTrigger":"LookInPlaceForFacesBodyPause","s3_BodyAngleRangeMin_deg":5.0,"s3_BodyAngleRangeMax_deg":20.0,"s3_HeadAngleRangeMin_deg":30.0,"s3_HeadAngleRangeMax_deg":42.0,"s4_BodyAngleRelativeRangeMin_deg":1.0,"s4_BodyAngleRelativeRangeMax_deg":10.0,"s4_HeadAngleRangeMin_deg":20.0,"s4_HeadAngleRangeMax_deg":45.0,"s4_HeadAngleChangesMin":2,"s4_HeadAngleChangesMax":2,"s4_WaitBetweenChangesMin_sec":0.0,"s4_WaitBetweenChangesMax_sec":0.0,"s4_WaitAnimTrigger":"LookInPlaceForFacesHeadMovePause","s5_BodyAngleRelativeRangeMin_deg":1.0,"s5_BodyAngleRelativeRangeMax_deg":5.0,"s5_HeadAngleRangeMin_deg":20.0,"s5_HeadAngleRangeMax_deg":40.0,"s6_BodyAngleRangeMin_deg":30.0,"s6_BodyAngleRangeMax_deg":65.0,"s6_HeadAngleRangeMin_deg":25.0,"s6_HeadAngleRangeMax_deg":42.0}} |
| hiking/Hiking_bringCubeToBeacon.json | Hiking_BringCubeToBeacon / BringCubeToBeacon | {"params":{"recentFailureCooldown_sec":45.0}} |
| hiking/Hiking_driveOffCharger.json | Hiking_DriveOffCharger / DriveOffCharger | {"extraDistanceToDrive_mm":45.0} |
| hiking/Hiking_firstLookIntro.json | Hiking_FirstLookIntro / PlayAnim | {"requiredRecentSwitchToParent_sec":0.25,"animTriggers":["HikingIntro"]} |
| hiking/Hiking_firstLookWakeUp.json | Hiking_FirstLookWakeUp / PlayAnim | {"requiredRecentDriveOffCharger_sec":1.0,"animTriggers":["HikingWakeUpOffCharger"]} |
| hiking/Hiking_lookInPlace360.json | Hiking_LookInPlace360 / ExploreLookAroundInPlace | {"params":{"behavior_ShouldResetTurnDirection":true,"behavior_ResetBodyFacingOnStart":true,"behavior_DistanceFromRecentLocationMin_mm":300.0,"behavior_ShouldLowerLift":true,"behavior_CanCarryCube":false,"behavior_RecentLocationsMax":5,"behavior_AngleOfFocus_deg":0.0,"behavior_NumberOfScansBeforeStop":1,"sx_BodyTurnSpeed_degPerSec":120.0,"sxt_HeadTurnSpeed_degPerSec":45.0,"sxh_HeadTurnSpeed_degPerSec":60.0,"s0_MainTurnCWChance":0.5,"s1_BodyAngleRangeMin_deg":10.0,"s1_BodyAngleRangeMax_deg":30.0,"s1_HeadAngleRangeMin_deg":-15.0,"s1_HeadAngleRangeMax_deg":-5.0,"s2_WaitMin_sec":0.5,"s2_WaitMax_sec":1.25,"s2_WaitAnimTrigger":"LookInPlaceForFacesBodyPause","s3_BodyAngleRangeMin_deg":5.0,"s3_BodyAngleRangeMax_deg":25.0,"s3_HeadAngleRangeMin_deg":-5.0,"s3_HeadAngleRangeMax_deg":5.0,"s4_BodyAngleRelativeRangeMin_deg":5.0,"s4_BodyAngleRelativeRangeMax_deg":5.0,"s4_HeadAngleRangeMin_deg":5.0,"s4_HeadAngleRangeMax_deg":20.0,"s4_HeadAngleChangesMin":2,"s4_HeadAngleChangesMax":4,"s4_WaitBetweenChangesMin_sec":0.1,"s4_WaitBetweenChangesMax_sec":0.5,"s4_WaitAnimTrigger":"LookInPlaceForFacesHeadMovePause","s5_BodyAngleRelativeRangeMin_deg":5.0,"s5_BodyAngleRelativeRangeMax_deg":5.0,"s5_HeadAngleRangeMin_deg":-5.0,"s5_HeadAngleRangeMax_deg":5.0,"s6_BodyAngleRangeMin_deg":30.0,"s6_BodyAngleRangeMax_deg":65.0,"s6_HeadAngleRangeMin_deg":-20.0,"s6_HeadAngleRangeMax_deg":-15.0}} |
| hiking/Hiking_lookInPlaceForUnknown.json | Hiking_LookInPlaceForUnknown / LookInPlaceMemoryMap | {"params":{"bodyTurnSpeed_degPerSec":180,"headTurnSpeed_degPerSec":90,"bodyAngleFromSectorCenterRangeMin_deg":0.0,"bodyAngleFromSectorCenterRangeMax_deg":5.0,"t1_headAngleAbsRangeMin_deg":-15.0,"t1_headAngleAbsRangeMax_deg":-10.0,"t2_headAngleAbsRangeMin_deg":-5.0,"t2_headAngleAbsRangeMax_deg":5.0,"prioritySectorCount":3,"lowPriorityScoreReduction":1.0,"distanceThresholdForLocations_mm":30.0,"maxPreviousLocationCount":3,"lookInPlaceAnimTrigger":"HikingLookAround"}} |
| hiking/Hiking_pounceOnMotion.json | Hiking_PounceOnMotion / PounceOnMotion | {"needsActionID":"Pounce","requiredUnlockId":"PounceOnMotionAction","maxNoGroundMotionBeforeBored_running_Sec":3.0,"maxNoGroundMotionBeforeBored_notRunning_Sec":1.5,"backUpDistance":-50.0,"TimeBeforeRotate_Sec":6.0,"searchAmplitudeDeg":90.0} |
| hiking/Hiking_rollCube.json | Hiking_RollCube / RollBlock | {"needsActionID":"RollACube","requiredUnlockId":"RollCube"} |
| hiking/Hiking_thinkAboutBeacons.json | Hiking_ThinkAboutBeacons / ThinkAboutBeacons | {"params":{"newAreaAnimTrigger":"HikingReactToNewArea","beaconRadius_mm":175}} |
| hiking/Hiking_visitInterestingEdge.json | Hiking_VisitInterestingEdge / VisitInterestingEdge | {"params":{"observeEdgeAnimTrigger":"HikingObserve","edgesNotFoundAnimTrigger":"HikingInterestingEdgeThought","squintStartAnimTrigger":"HikingSquintStart","squintLoopAnimTrigger":"HikingSquintLoop","squintEndAnimTrigger":"HikingSquintEnd","allowGoalsBehindOtherEdges":false,"distanceFromLookAtPointMin_mm":105.0,"distanceFromLookAtPointMax_mm":110.0,"distanceInsideGoalToLookAt_mm":15.0,"accuracyDistanceFromBorder_mm":20.0,"observationDistanceFromBorder_mm":18.0,"borderApproachSpeed_mmps":50.0,"additionalClearanceInFront_mm":0.0,"additionalClearanceBehind_mm":10.0,"vantagePointAngleOffsetPerTry_deg":20,"vantagePointAngleOffsetTries":1,"forwardConeHalfWidthAtRobot_mm":80.0,"forwardConeFarPlaneDistFromRobot_mm":140.0,"forwardConeHalfWidthAtFarPlane_mm":120.0}} |
| interactWithFaces.json | InteractWithFaces / InteractWithFaces | {"params":{"minTimeToTrackFace_s":8.0,"maxTimeToTrackFace_s":15.0,"clampSmallAngles":true,"minClampPeriod_s":0.2,"maxClampPeriod_s":0.7}} |
| knockOverCubes.json | KnockOverCubes / KnockOverCubes | {"needsActionID":"KnockDownCubes","requiredUnlockId":"KnockOverThreeCubeStack","minimumStackHeight":3,"reachForBlockTrigger":"KnockOverGrabAttempt","knockOverEyesTrigger":"KnockOverEyes","knockOverSuccessTrigger":"KnockOverSuccess","knockOverFailureTrigger":"KnockOverFailure","knockOverPutDownTrigger":"PutDownBlockPutDown"} |
| needs/needs_MildLowEnergyRequest.json | Needs_MildLowEnergyRequest / ExpressNeeds | {"animTriggers":["NeedsMildLowEnergyRequest"],"need":"Energy","needBracket":"Warning","cooldown":{"nodes":[{"x":0.0,"y":20.0},{"x":0.1,"y":20.0},{"x":0.5,"y":60.0},{"x":1.0,"y":60.0}]}} |
| needs/needs_MildLowPlayRequest.json | Needs_MildLowPlayRequest / ExpressNeeds | {"animTriggers":["NeedsMildLowPlayRequest"],"need":"Play","needBracket":"Warning","cooldown":{"nodes":[{"x":0.0,"y":20.0},{"x":0.1,"y":20.0},{"x":0.5,"y":60.0},{"x":1.0,"y":60.0}]}} |
| needs/needs_MildLowRepairRequest.json | Needs_MildLowRepairRequest / ExpressNeeds | {"animTriggers":["NeedsMildLowRepairRequest"],"need":"Repair","needBracket":"Warning","cooldown":{"nodes":[{"x":0.0,"y":20.0},{"x":0.1,"y":20.0},{"x":0.5,"y":60.0},{"x":1.0,"y":60.0}]}} |
| needs/needs_SevereLowEnergyForcedGetOut.json | Needs_SevereLowEnergyForcedGetOut / ExpressNeeds | {"animTriggers":["NeedsSevereLowEnergyForceGetOut"],"need":"Energy","needBracket":"Critical","shouldClearExpressedState":true,"caresAboutExpressedState":true,"cooldown":{"nodes":[{"x":0.0,"y":0.0}]}} |
| needs/needs_SevereLowEnergyGetIn.json | Needs_SevereLowEnergyGetIn / PlayAnimOnNeedsChange | {"animTriggers":["NeedsSevereLowEnergyGetIn"],"need":"Energy"} |
| needs/needs_SevereLowEnergyState.json | Needs_SevereLowEnergyState / DriveInDesperation | {"useCubes":true,"minTimeToIdle":1.5,"maxTimeToIdle":6.5,"requestAnimTrigger":"NeedsSevereLowEnergyRequest","motionProfile":{"speed_mmps":40.0,"accel_mmps2":50.0,"decel_mmps2":500.0,"pointTurnSpeed_rad_per_sec":1.5,"pointTurnAccel_rad_per_sec2":2.0,"pointTurnDecel_rad_per_sec2":10.0,"dockSpeed_mmps":60.0,"dockAccel_mmps2":200.0,"dockDecel_mmps2":500.0,"reverseSpeed_mmps":40.0,"isCustom":1}} |
| needs/needs_SevereLowPlayBored.json | Needs_SevereLowPlayBored / ExpressNeeds | {"animTriggers":["NothingToDoBoredIntro","NothingToDoBoredEvent","NothingToDoBoredOutro"],"need":"Play","needBracket":"Critical","requiredSevereNeedsState":"Play","cooldown":{"nodes":[{"x":0.0,"y":30.0},{"x":0.1,"y":60.0}]}} |
| needs/needs_SevereLowPlayGetIn.json | Needs_SevereLowPlayGetIn / PlayAnimOnNeedsChange | {"animTriggers":["NeedsSevereLowPlayGetIn"],"need":"Play"} |
| needs/needs_SevereLowPlayRequest.json | Needs_SevereLowPlayRequest / ExpressNeeds | {"animTriggers":["NeedsSevereLowPlayRequest"],"need":"Play","needBracket":"Critical","requiredSevereNeedsState":"Play","cooldown":{"nodes":[{"x":0.0,"y":5.0},{"x":0.1,"y":60.0}]}} |
| needs/needs_SevereLowRepairGetIn.json | Needs_SevereLowRepairGetIn / PlayAnimOnNeedsChange | {"animTriggers":["NeedsSevereLowRepairGetIn"],"need":"Repair"} |
| needs/needs_SevereLowRepairState.json | Needs_SevereLowRepairState / DriveInDesperation | {"useCubes":false,"minTimeToIdle":5.0,"maxTimeToIdle":20.0,"requestAnimTrigger":"NeedsSevereLowRepairRequest","motionProfile":{"speed_mmps":50.0,"accel_mmps2":500.0,"decel_mmps2":50.0,"pointTurnSpeed_rad_per_sec":1.5,"pointTurnAccel_rad_per_sec2":10.0,"pointTurnDecel_rad_per_sec2":2.0,"dockSpeed_mmps":60.0,"dockAccel_mmps2":200.0,"dockDecel_mmps2":500.0,"reverseSpeed_mmps":120.0,"isCustom":1}} |
| needs/needs_Wait.json | Needs_Wait / Wait | {} |
| popAWheelie.json | PopAWheelie / PopAWheelie | {"needsActionID":"PopAWheelie","requiredUnlockId":"PopAWheelieAction","shouldHandleConfirmedObject":false,"shouldHandlePossibleObject":false,"considerThisHasRunForBehaviorObjective":"PoppedWheelie"} |
| pounceOnMotion_socialize.json | PounceOnMotion_Socialize / PounceOnMotion | {"needsActionID":"Pounce","requiredUnlockId":"PounceOnMotionAction","maxNoGroundMotionBeforeBored_running_Sec":20.0,"maxNoGroundMotionBeforeBored_notRunning_Sec":3.0,"backUpDistance":-50.0,"timeBeforeRotate_Sec":6.0,"oddsOfPouncingOnTurn":0.35,"searchAmplitudeDeg":90.0} |
| putDownBlock.json | PutDownBlock / PutDownBlock | {} |
| putDownBlockNothingToDo.json | PutDownBlockNothingToDo / PutDownBlock | {} |
| putDownDispatch/PutDownDispatch_LookForFaceAndCube.json | PutDownDispatch_LookForFaceAndCube / LookForFaceAndCube | {"params":{"bodyTurnSpeed_degPerSec":180,"headTurnSpeed_degPerSec":120,"face_headAngleAbsRangeMin_deg":30,"face_headAngleAbsRangeMax_deg":42,"face_bodyAngleRelRangeMin_deg":10,"face_bodyAngleRelRangeMax_deg":30,"face_sidePicks":2,"cube_headAngleAbsRangeMin_rad":-5,"cube_headAngleAbsRangeMax_rad":5,"cube_bodyAngleRelRangeMin_rad":10,"cube_bodyAngleRelRangeMax_rad":30,"cube_sidePicks":1,"verifySeenFaces":true,"stopBehaviorOnAnyFace":false,"stopBehaviorOnNamedFace":true,"lookInPlaceAnimTrigger":"HikingLookAround"}} |
| requestGame/requestCozmoPerforms.json | RequestCozmoPerforms / RequestGameSimple | {"requiredUnlockId":"CozmoPerforms","zero_block_config":{"initial_animName":"RequestGameSpeedTapInitial0","preDrive_animName":"RequestGameSpeedTapPreDrive0","request_animName":"RequestGameSpeedTapRequest0","idle_animName":"RequestGameSpeedTapIdle0","deny_animName":"RequestGameSpeedTapDeny0","minRequestDelay_s":20.0,"score_factor":0.5},"one_block_config":{"initial_animName":"RequestGameSpeedTapInitial1","preDrive_animName":"RequestGameSpeedTapPreDrive1","request_animName":"RequestGameSpeedTapRequest1","idle_animName":"RequestGameSpeedTapIdle1","deny_animName":"RequestGameSpeedTapDeny1","minRequestDelay_s":20.0},"after_place_backup_dist_mm":60.0,"after_place_backup_speed_mmps":80.0,"pickup_motion_profile":{"speed_mmps":80.0},"place_motion_profile":{"speed_mmps":120.0,"pointTurnSpeed_rad_per_sec":2.5,"reverseSpeed_mmps":80.0},"place_position_threshold_mm":20.0,"place_position_threshold_rads":0.261799387799} |
| requestGame/requestDroneMode.json | RequestDroneMode / RequestGameSimple | {"requiredUnlockId":"DroneModeGame","zero_block_config":{"initial_animName":"RequestGameSpeedTapInitial0","preDrive_animName":"RequestGameSpeedTapPreDrive0","request_animName":"RequestGameSpeedTapRequest0","idle_animName":"RequestGameSpeedTapIdle0","deny_animName":"RequestGameSpeedTapDeny0","minRequestDelay_s":20.0,"score_factor":0.5},"one_block_config":{"initial_animName":"RequestGameSpeedTapInitial1","preDrive_animName":"RequestGameSpeedTapPreDrive1","request_animName":"RequestGameSpeedTapRequest1","idle_animName":"RequestGameSpeedTapIdle1","deny_animName":"RequestGameSpeedTapDeny1","minRequestDelay_s":20.0},"after_place_backup_dist_mm":60.0,"after_place_backup_speed_mmps":80.0,"pickup_motion_profile":{"speed_mmps":80.0},"place_motion_profile":{"speed_mmps":120.0,"pointTurnSpeed_rad_per_sec":2.5,"reverseSpeed_mmps":80.0},"place_position_threshold_mm":20.0,"place_position_threshold_rads":0.261799387799} |
| requestGame/requestKeepAway.json | RequestKeepAway / RequestGameSimple | {"requiredUnlockId":"KeepawayGame","zero_block_config":{"initial_animName":"RequestGameKeepAwayInitial0","preDrive_animName":"RequestGameKeepAwayPreDrive0","request_animName":"RequestGameKeepAwayRequest0","idle_animName":"RequestGameKeepAwayIdle0","deny_animName":"RequestGameKeepAwayDeny0","minRequestDelay_s":20.0,"score_factor":0.5},"one_block_config":{"initial_animName":"RequestGameKeepAwayInitial1","preDrive_animName":"RequestGameKeepAwayPreDrive1","request_animName":"RequestGameKeepAwayRequest1","idle_animName":"RequestGameKeepAwayIdle1","deny_animName":"RequestGameKeepAwayDeny1","minRequestDelay_s":20.0},"after_place_backup_dist_mm":60.0,"after_place_backup_speed_mmps":80.0,"pickup_motion_profile":{"speed_mmps":80.0},"place_motion_profile":{"speed_mmps":120.0,"pointTurnSpeed_rad_per_sec":2.5,"reverseSpeed_mmps":80.0},"place_position_threshold_mm":20.0,"place_position_threshold_rads":0.261799387799} |
| requestGame/requestMemoryMatch.json | RequestMemoryMatch / RequestGameSimple | {"requiredUnlockId":"MemoryMatchGame","zero_block_config":{"initial_animName":"RequestGameMemoryMatchInitial0","preDrive_animName":"RequestGameMemoryMatchPreDrive0","request_animName":"RequestGameMemoryMatchRequest0","idle_animName":"RequestGameMemoryMatchIdle0","deny_animName":"RequestGameMemoryMatchDeny0","minRequestDelay_s":20.0,"score_factor":0.5},"one_block_config":{"initial_animName":"RequestGameMemoryMatchInitial1","preDrive_animName":"RequestGameMemoryMatchPreDrive1","request_animName":"RequestGameMemoryMatchRequest1","idle_animName":"RequestGameMemoryMatchIdle1","deny_animName":"RequestGameMemoryMatchDeny1","minRequestDelay_s":20.0},"after_place_backup_dist_mm":60.0,"after_place_backup_speed_mmps":80.0,"pickup_motion_profile":{"speed_mmps":80.0},"place_motion_profile":{"speed_mmps":120.0,"pointTurnSpeed_rad_per_sec":2.5,"reverseSpeed_mmps":80.0},"place_position_threshold_mm":20.0,"place_position_threshold_rads":0.261799387799} |
| requestGame/requestSpeedTap.json | RequestSpeedTap / RequestGameSimple | {"requiredUnlockId":"QuickTapGame","zero_block_config":{"initial_animName":"RequestGameSpeedTapInitial0","preDrive_animName":"RequestGameSpeedTapPreDrive0","request_animName":"RequestGameSpeedTapRequest0","idle_animName":"RequestGameSpeedTapIdle0","deny_animName":"RequestGameSpeedTapDeny0","minRequestDelay_s":20.0,"score_factor":0.5},"one_block_config":{"initial_animName":"RequestGameSpeedTapInitial1","preDrive_animName":"RequestGameSpeedTapPreDrive1","request_animName":"RequestGameSpeedTapRequest1","idle_animName":"RequestGameSpeedTapIdle1","deny_animName":"RequestGameSpeedTapDeny1","minRequestDelay_s":20.0},"after_place_backup_dist_mm":60.0,"after_place_backup_speed_mmps":80.0,"pickup_motion_profile":{"speed_mmps":80.0},"place_motion_profile":{"speed_mmps":120.0,"pointTurnSpeed_rad_per_sec":2.5,"reverseSpeed_mmps":80.0},"place_position_threshold_mm":20.0,"place_position_threshold_rads":0.261799387799} |
| rollBlockOnSide.json | RollBlockOnSide / RollBlock | {"needsActionID":"RollACube","requiredUnlockId":"RollCube"} |
| rollBlockOnSideLowScore.json | RollBlockOnSideLowScore / RollBlock | {"needsActionID":"RollACube","requiredUnlockId":"RollCube"} |
| singing/Singing_AbaDaba.json | Singing_AbaDaba / Singing | {"requiredUnlockId":"Singing_AbaDaba","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Aba_Daba"} |
| singing/Singing_BeautifulDreamer.json | Singing_BeautifulDreamer / Singing | {"requiredUnlockId":"Singing_BeautifulDreamer","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Beautiful_Dreamer"} |
| singing/Singing_Beethovens5th.json | Singing_Beethovens5th / Singing | {"requiredUnlockId":"Singing_Beethovens5th","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Beethovens_5Th"} |
| singing/Singing_Bingo.json | Singing_Bingo / Singing | {"requiredUnlockId":"Singing_Bingo","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Bingo"} |
| singing/Singing_BuffaloGals.json | Singing_BuffaloGals / Singing | {"requiredUnlockId":"Singing_BuffaloGals","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Buffalo_Gals"} |
| singing/Singing_Camptown.json | Singing_Camptown / Singing | {"requiredUnlockId":"Singing_Camptown","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Camptown_Races"} |
| singing/Singing_CanCan1.json | Singing_CanCan1 / Singing | {"requiredUnlockId":"Singing_CanCan1","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Can_Can_1"} |
| singing/Singing_CanCan2.json | Singing_CanCan2 / Singing | {"requiredUnlockId":"Singing_CanCan2","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Can_Can_2"} |
| singing/Singing_DannyBoy.json | Singing_DannyBoy / Singing | {"requiredUnlockId":"Singing_DannyBoy","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Danny_Boy"} |
| singing/Singing_EntryOfTheGladiators.json | Singing_EntryOfTheGladiators / Singing | {"requiredUnlockId":"Singing_EntryOfTheGladiators","audioSwitchGroup":"Cozmo_Sings_120Bpm","audioSwitch":"Cozmo_Sings_Entry_Of_The_Gladiators"} |
| singing/Singing_FarmerInTheDell.json | Singing_FarmerInTheDell / Singing | {"requiredUnlockId":"Singing_FarmerInTheDell","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Farmer_In_The_Dell"} |
| singing/Singing_FrereJacques.json | Singing_FrereJacques / Singing | {"requiredUnlockId":"Singing_FrereJacques","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Frere_Jacques"} |
| singing/Singing_HelloMyBaby.json | Singing_HelloMyBaby / Singing | {"requiredUnlockId":"Singing_HelloMyBaby","audioSwitchGroup":"Cozmo_Sings_120Bpm","audioSwitch":"Cozmo_Sings_Hello_My_Baby"} |
| singing/Singing_ItsyBitsySpider.json | Singing_ItsyBitsySpider / Singing | {"requiredUnlockId":"Singing_ItsyBitsySpider","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Itsy_Bitsy_Spider"} |
| singing/Singing_LaPaloma.json | Singing_LaPaloma / Singing | {"requiredUnlockId":"Singing_LaPaloma","audioSwitchGroup":"Cozmo_Sings_120Bpm","audioSwitch":"Cozmo_Sings_La_Paloma"} |
| singing/Singing_LondonBridge.json | Singing_LondonBridge / Singing | {"requiredUnlockId":"Singing_LondonBridge","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_London_Bridge"} |
| singing/Singing_MaryHadALittleLamb.json | Singing_MaryHadALittleLamb / Singing | {"requiredUnlockId":"Singing_MaryHadALittleLamb","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Mary_Had_A_Little_Lamb"} |
| singing/Singing_MountainKing.json | Singing_MountainKing / Singing | {"requiredUnlockId":"Singing_MountainKing","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Mountain_King"} |
| singing/Singing_MuffinMan.json | Singing_MuffinMan / Singing | {"requiredUnlockId":"Singing_MuffinMan","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Muffin_Man"} |
| singing/Singing_MulberryBush.json | Singing_MulberryBush / Singing | {"requiredUnlockId":"Singing_MulberryBush","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Mulberry_Bush"} |
| singing/Singing_MussIDenn.json | Singing_MussIDenn / Singing | {"requiredUnlockId":"Singing_MussIDenn","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Muss_I_Denn"} |
| singing/Singing_OdeToJoy.json | Singing_OdeToJoy / Singing | {"requiredUnlockId":"Singing_OdeToJoy","audioSwitchGroup":"Cozmo_Sings_120Bpm","audioSwitch":"Cozmo_Sings_Ode_To_Joy"} |
| singing/Singing_PachebelCanon.json | Singing_PachebelCanon / Singing | {"requiredUnlockId":"Singing_PachebelCanon","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Pachebel_Canon"} |
| singing/Singing_PopGoesTheWeasel.json | Singing_PopGoesTheWeasel / Singing | {"requiredUnlockId":"Singing_PopGoesTheWeasel","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Pop_Goes_The_Weasel"} |
| singing/Singing_RowYourBoat.json | Singing_RowYourBoat / Singing | {"requiredUnlockId":"Singing_RowYourBoat","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Row_Your_Boat"} |
| singing/Singing_Sakura.json | Singing_Sakura / Singing | {"requiredUnlockId":"Singing_Sakura","audioSwitchGroup":"Cozmo_Sings_120Bpm","audioSwitch":"Cozmo_Sings_Sakura"} |
| singing/Singing_SilveryMoon.json | Singing_SilveryMoon / Singing | {"requiredUnlockId":"Singing_SilveryMoon","audioSwitchGroup":"Cozmo_Sings_120Bpm","audioSwitch":"Cozmo_Sings_Silvery_Moon"} |
| singing/Singing_TaRaRaBoom.json | Singing_TaRaRaBoom / Singing | {"requiredUnlockId":"Singing_TaRaRaBoom","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Ta_Ra_Ra_Boom"} |
| singing/Singing_TakeMeOutToTheBallgame.json | Singing_TakeMeOutToTheBallgame / Singing | {"requiredUnlockId":"Singing_TakeMeOutToTheBallgame","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Take_Me_Out_To_The_Ballgame"} |
| singing/Singing_TisketTasket.json | Singing_TisketTasket / Singing | {"requiredUnlockId":"Singing_TisketTasket","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Tisket_Tasket"} |
| singing/Singing_Toccata.json | Singing_Toccata / Singing | {"requiredUnlockId":"Singing_Toccata","audioSwitchGroup":"Cozmo_Sings_120Bpm","audioSwitch":"Cozmo_Sings_Toccata"} |
| singing/Singing_TurkeyInTheStraw.json | Singing_TurkeyInTheStraw / Singing | {"requiredUnlockId":"Singing_TurkeyInTheStraw","audioSwitchGroup":"Cozmo_Sings_120Bpm","audioSwitch":"Cozmo_Sings_Turkey_In_The_Straw"} |
| singing/Singing_TwinkleTwinkle.json | Singing_TwinkleTwinkle / Singing | {"requiredUnlockId":"Singing_TwinkleTwinkle","audioSwitchGroup":"Cozmo_Sings_120Bpm","audioSwitch":"Cozmo_Sings_Twinkle_Twinkle"} |
| singing/Singing_VivaldiSpring.json | Singing_VivaldiSpring / Singing | {"requiredUnlockId":"Singing_VivaldiSpring","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Vivaldi_Spring"} |
| singing/Singing_WaterMusic.json | Singing_WaterMusic / Singing | {"requiredUnlockId":"Singing_WaterMusic","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Water_Music"} |
| singing/Singing_WildAboutHarry.json | Singing_WildAboutHarry / Singing | {"requiredUnlockId":"Singing_WildAboutHarry","audioSwitchGroup":"Cozmo_Sings_120Bpm","audioSwitch":"Cozmo_Sings_Wild_About_Harry"} |
| singing/Singing_WilliamTell.json | Singing_WilliamTell / Singing | {"requiredUnlockId":"Singing_WilliamTell","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_William_Tell"} |
| singing/Singing_YankeeDoodle.json | Singing_YankeeDoodle / Singing | {"requiredUnlockId":"Singing_YankeeDoodle","audioSwitchGroup":"Cozmo_Sings_80Bpm","audioSwitch":"Cozmo_Sings_Yankee_Doodle"} |
| singing/Singing_YellowRose.json | Singing_YellowRose / Singing | {"requiredUnlockId":"Singing_YellowRose","audioSwitchGroup":"Cozmo_Sings_100Bpm","audioSwitch":"Cozmo_Sings_Yellow_Rose"} |
| sparkable/sparksBringCubeToBeacon.json | SparksBringCubeToBeacon / BringCubeToBeacon | {"params":{"recentFailureCooldown_sec":5.0}} |
| sparkable/sparksCheckForStackAtInterval.json | SparksCheckForStackAtInterval / CheckForStackAtInterval | {"delayBetweenChecks":15.0} |
| sparkable/sparksCubeLiftWorkout.json | SparksCubeLiftWorkout / CubeLiftWorkout | {"needsActionID":"Workout_Sparked","requiredUnlockId":"Workout"} |
| sparkable/sparksFindFaces.json | SparksFindFaces / FindFaces | {"maxFaceAgeToLook_ms":120000,"params":{"behavior_ShouldResetTurnDirection":true,"behavior_ResetBodyFacingOnStart":true,"behavior_ShouldLowerLift":true,"behavior_CanCarryCube":false,"behavior_DistanceFromRecentLocationMin_mm":100.0,"behavior_RecentLocationsMax":0,"behavior_AngleOfFocus_deg":30.0,"behavior_NumberOfScansBeforeStop":0,"sx_BodyTurnSpeed_degPerSec":150.0,"sxt_HeadTurnSpeed_degPerSec":60.0,"sxh_HeadTurnSpeed_degPerSec":90.0,"s0_MainTurnCWChance":0.5,"s1_BodyAngleRangeMin_deg":10.0,"s1_BodyAngleRangeMax_deg":30.0,"s1_HeadAngleRangeMin_deg":25.0,"s1_HeadAngleRangeMax_deg":42.0,"s2_WaitMin_sec":0.3,"s2_WaitMax_sec":0.7,"s2_WaitAnimTrigger":"LookInPlaceForFacesBodyPause","s3_BodyAngleRangeMin_deg":5.0,"s3_BodyAngleRangeMax_deg":25.0,"s3_HeadAngleRangeMin_deg":30.0,"s3_HeadAngleRangeMax_deg":42.0,"s4_BodyAngleRelativeRangeMin_deg":1.0,"s4_BodyAngleRelativeRangeMax_deg":10.0,"s4_HeadAngleRangeMin_deg":20.0,"s4_HeadAngleRangeMax_deg":45.0,"s4_HeadAngleChangesMin":2,"s4_HeadAngleChangesMax":3,"s4_WaitBetweenChangesMin_sec":0.01,"s4_WaitBetweenChangesMax_sec":0.2,"s4_WaitAnimTrigger":"LookInPlaceForFacesHeadMovePause","s5_BodyAngleRelativeRangeMin_deg":1.0,"s5_BodyAngleRelativeRangeMax_deg":5.0,"s5_HeadAngleRangeMin_deg":20.0,"s5_HeadAngleRangeMax_deg":40.0,"s6_BodyAngleRangeMin_deg":30.0,"s6_BodyAngleRangeMax_deg":65.0,"s6_HeadAngleRangeMin_deg":25.0,"s6_HeadAngleRangeMax_deg":42.0}} |
| sparkable/sparksFireTruckAlarm.json | SparksFireTruckAlarm / FireTruckAlarm | {"needsActionID":"FireTruckAlarm","executableBehaviorType":"FireTruckAlarm","requiredUnlockId":"FireTruckAlarm","isBlockRotationImportant":false,"CSharpTrickFreeplayCooldown":180} |
| sparkable/sparksFistBump.json | SparksFistBump / FistBump | {"needsActionID":"FistBump_Sparked","requiredUnlockId":"FistBump","maxTimeToLookForFace_s":5.0,"abortIfNoFaceFound":false} |
| sparkable/sparksKnockOverCubes.json | SparksKnockOverCubes / KnockOverCubes | {"needsActionID":"KnockDownCubes_Sparked","executableBehaviorType":"KnockOverCubes","requiredUnlockId":"KnockOverThreeCubeStack","minimumStackHeight":2,"reachForBlockTrigger":"KnockOverGrabAttempt","knockOverEyesTrigger":"KnockOverEyes","knockOverSuccessTrigger":"KnockOverSuccess","knockOverFailureTrigger":"KnockOverFailure","knockOverPutDownTrigger":"PutDownBlockPutDown"} |
| sparkable/sparksLookInPlace.json | SparksLookInPlace / ExploreLookAroundInPlace | {"executableBehaviorType":"LookAroundInPlace","params":{"behavior_ShouldResetTurnDirection":true,"behavior_ResetBodyFacingOnStart":true,"behavior_DistanceFromRecentLocationMin_mm":300.0,"behavior_ShouldLowerLift":true,"behavior_CanCarryCube":true,"behavior_RecentLocationsMax":0,"behavior_AngleOfFocus_deg":0.0,"sx_BodyTurnSpeed_degPerSec":120.0,"sxt_HeadTurnSpeed_degPerSec":45.0,"sxh_HeadTurnSpeed_degPerSec":60.0,"s0_MainTurnCWChance":0.5,"s1_BodyAngleRangeMin_deg":40.0,"s1_BodyAngleRangeMax_deg":55.0,"s1_HeadAngleRangeMin_deg":-5.0,"s1_HeadAngleRangeMax_deg":5.0,"s2_WaitMin_sec":0.2,"s2_WaitMax_sec":0.75,"s2_WaitAnimTrigger":"","s3_BodyAngleRangeMin_deg":0.0,"s3_BodyAngleRangeMax_deg":15.0,"s3_HeadAngleRangeMin_deg":-5.0,"s3_HeadAngleRangeMax_deg":5.0,"s4_BodyAngleRelativeRangeMin_deg":5.0,"s4_BodyAngleRelativeRangeMax_deg":5.0,"s4_HeadAngleRangeMin_deg":5.0,"s4_HeadAngleRangeMax_deg":5.0,"s4_HeadAngleChangesMin":0,"s4_HeadAngleChangesMax":0,"s4_WaitBetweenChangesMin_sec":0.1,"s4_WaitBetweenChangesMax_sec":0.1,"s4_WaitAnimTrigger":"","s5_BodyAngleRelativeRangeMin_deg":5.0,"s5_BodyAngleRelativeRangeMax_deg":5.0,"s5_HeadAngleRangeMin_deg":-5.0,"s5_HeadAngleRangeMax_deg":5.0,"s6_BodyAngleRangeMin_deg":30.0,"s6_BodyAngleRangeMax_deg":65.0,"s6_HeadAngleRangeMin_deg":-5.0,"s6_HeadAngleRangeMax_deg":5.0}} |
| sparkable/sparksPeekAboo.json | SparksPeekABoo / PeekABoo | {"needsActionID":"PeekAboo_Sparked","requiredUnlockId":"PeekABoo","minTimesPeekBeforeQuit":3,"maxTimesPeekBeforeQuit":3,"noUserInteractionTimeout_numIdles":3,"numReRequestsPerTimeout":2,"maxTimeOldestFaceToConsider_Sec":10,"requireFaceConfirmBeforeRequest":false,"minCooldown_Sec":0,"playGetIn":false} |
| sparkable/sparksPickupCube.json | SparksPickUpCube / PickUpAndPutDownCube | {"needsActionID":"PickupCube_Sparked","requiredUnlockId":"PickupCube"} |
| sparkable/sparksPickupSingleCubeForPyramid.json | SparksPickupSingleCubeForPyramid / PickUpCube | {"requiredUnlockId":"PickupCube","ignoreCubesInBlockConfigTypes":["Pyramid","PyramidBase"]} |
| sparkable/sparksPickupSingleCubeToStack.json | SparksPickupSingleCubeToStack / PickUpCube | {"requiredUnlockId":"PickupCube"} |
| sparkable/sparksPopAWheelie.json | SparksPopAWheelie / PopAWheelie | {"needsActionID":"PopAWheelie_Sparked","requiredUnlockId":"PopAWheelieAction","shouldHandleConfirmedObject":false,"shouldHandlePossibleObject":false} |
| sparkable/sparksPounceOnMotion.json | SparksPounceOnMotion / PounceOnMotion | {"needsActionID":"Pounce_Sparked","executableBehaviorType":"PounceOnMotion","maxNoGroundMotionBeforeBored_running_Sec":60.0,"maxNoGroundMotionBeforeBored_notRunning_Sec":60.0,"maxTimeBehaviorTimeout_Sec":60.0,"timeBeforeRotate_Sec":3.0,"searchAmplitudeDeg":90.0,"oddsOfPouncingOnTurn":0.35,"backUpDistance":-50.0} |
| sparkable/sparksPutDownBlock.json | SparksPutDownBlock / PutDownBlock | {} |
| sparkable/sparksRollBlock.json | SparksRollBlock / RollBlock | {"needsActionID":"RollACube_Sparked","executableBehaviorType":"RollBlock","requiredUnlockId":"RollCube","isBlockRotationImportant":false} |
| sparkable/sparksStackBlock.json | SparksStackBlock / StackBlocks | {"needsActionID":"StackCube_Sparked","requiredUnlockId":"StackTwoCubes","stackInAnyOrientation":true} |
| sparkable/sparksThinkAboutBeacons.json | SparksThinkAboutBeacons / ThinkAboutBeacons | {"params":{"newAreaAnimTrigger":"HikingReactToNewArea","beaconRadius_mm":75}} |
| sparkable/sparksTrackLaser.json | SparksTrackLaser / TrackLaser | {"executableBehaviorType":"TrackLaser","needsActionID":"Laser_Sparked","alwaysStreamline":true,"skipGetOutAnim":true,"startIfLaserSeenWithin_sec":1.0,"maxDistToGetAttention_mm":120.0,"darkenedExposure_ms":1.0,"darkenedGain":0.1,"numImagesToWaitForExposureChange":5,"imageMeanFractionForExposureChange":0.5,"searchAmplitude_deg":90.0,"maxTimeBehaviorTimeout_sec":120.0,"maxTimeBeforeRotate_sec":1.25,"trackingTimeout_sec":1.25,"pounceAfterTrackingFor_sec":0.6,"pounceIfWithinDist_mm":55.0,"pouncePanTol_deg":10.0,"pounceTiltTol_deg":15.0,"backupDistAfterPounce_mm":-15.0,"backupDurationAfterPounce_sec":0.25,"randomInitialSearchPanMin_deg":20.0,"randomInitialSearchPanMax_deg":45.0,"minPanDuration_sec":0.3,"maxPanDuration_sec":0.4,"minTimeToReachLaser_sec":0.5,"maxTimeToReachLaser_sec":0.7,"predictionDuration_sec":2.0,"trackingTimeToAchieveObjective_sec":2.5,"maxTimeToConfirm_ms":5000.0,"maxLostLaserTimeoutGraph_sec":{"nodes":[{"x":0.0,"y":8.0},{"x":20.0,"y":8.0},{"x":20.0,"y":5.0},{"x":60.0,"y":5.0},{"x":60.0,"y":3.0}]}} |
| sparkable/sparksVisitPossibleMarker.json | SparksVisitPossibleMarker / ExploreVisitPossibleMarker | {} |
| stackBlocks.json | StackBlocks / StackBlocks | {"needsActionID":"StackCube","executableBehaviorType":"StackBlocks","requiredUnlockId":"StackTwoCubes"} |
| userInteractive/bouncer.json | Bouncer / Bouncer | {} |
| userInteractive/fistBump.json | FistBump / FistBump | {"needsActionID":"FistBump","executableBehaviorType":"FistBump","requiredUnlockId":"FistBump","maxTimeToLookForFace_s":3.0,"abortIfNoFaceFound":true,"updateLastCompletionTime":true} |
| userInteractive/guardDog.json | GuardDog / GuardDog | {"requiredUnlockId":"GuardDog"} |

## Movement, eyes, lights and sound

The engine maps an animation trigger to a group. Group entries specify animation names, moods, weights and cooldowns. An animation can contain separate head, lift, body, face, backpack and audio tracks. The catalog records their timestamps and parameters. Wwise can select a recording within a voice family. A group name alone cannot identify the clip heard in a particular run. See [reaction groups and timelines](reaction-catalog.json), [audio catalog](audio-catalog.json) and [measured voice families](../audio-design.md).

| Engine animation trigger | Group |
|---|---|
| AcknowledgeFaceInitPause | ag_pause_idle |
| AcknowledgeFaceNamed | ag_freeplay_reacttoface_sayname |
| AcknowledgeFaceUnnamed | ag_freeplay_reacttoface_unidentified |
| AcknowledgeObject | ag_reacttoblock_react_short |
| AskToBeRightedLeft | ag_reacttocliff_stuckleftside_01 |
| AskToBeRightedRight | ag_reacttocliff_stuckrightside_01 |
| AudioTestAnim | ag_audio_test |
| BlockReact | ag_blockreact |
| BuildPyramidFirstBlockOnSide | ag_pyramid_reacttocube_frustrated_low |
| BuildPyramidFirstBlockUpright | ag_pyramid_reacttocube_happy_low |
| BuildPyramidLookForFace | ag_pyramid_lookforface |
| BuildPyramidReactToBase | ag_pyramid_rt2blocks |
| BuildPyramidSecondBlockOnSide | ag_pyramid_reacttocube_frustrated_mid |
| BuildPyramidSecondBlockUpright | ag_pyramid_reacttocube_happy_mid |
| BuildPyramidSuccess | ag_pyramid_success |
| BuildPyramidThankUser | ag_pyramid_thankyou |
| BuildPyramidThirdBlockOnSide | ag_pyramid_reacttocube_frustrated_high |
| BuildPyramidThirdBlockUpright | ag_pyramid_reacttocube_happy_high |
| BouncerGetIn | ag_bouncer_getin_01 |
| BouncerGetOut | ag_bouncer_getout_01 |
| BouncerIdeaToPlay | ag_bouncer_ideatoplay_01 |
| BouncerIntoScore1 | ag_bouncer_intoscore_01 |
| BouncerIntoScore2 | ag_bouncer_intoscore_02 |
| BouncerIntoScore3 | ag_bouncer_intoscore_03 |
| BouncerRequestToPlay | ag_bouncer_requesttoplay_01 |
| BouncerTimeout | ag_bouncer_timeout_01 |
| BouncerWait | ag_bouncer_wait_01 |
| CantHandleTallStack | ag_reacttoblock_3blocktower_upset |
| PatternGuessNewIdea | ag_patternguessnewidea |
| PatternGuessThinking | ag_patternguessthinking |
| CodeLab123Go | ag_codelab_123go |
| CodeLabAmazed | ag_codelab_lightshow_amazed |
| CodeLabBlink | ag_codelab_blink |
| CodeLabBored | ag_codelab_bored |
| CodeLabCat | ag_codelab_cat |
| CodeLabCelebrate | ag_codelab_cubewhack_celebration |
| CodeLabChatty | ag_codelab_chatty |
| CodeLabChicken | ag_codelab_chicken_01 |
| CodeLabConducting | ag_codelab_tinyorchestra_conducting |
| CodeLabCow | ag_codelab_cow_01 |
| CodeLabCurious | ag_codelab_magicfortuneteller_inquistive |
| CodeLabDancingMambo | ag_codelab_dancing_mambo |
| CodeLabDejected | ag_codelab_dejected |
| CodeLabDizzy | ag_codelab_magicfortuneteller_shake |
| CodeLabDizzyEnd | ag_codelab_magicfortuneteller_shakestop |
| CodeLabDog | ag_codelab_dog |
| CodeLabDuck | ag_codelab_duck_01 |
| CodeLabElephant | ag_codelab_elephant_01 |
| CodeLabEnergyEat | ag_codelab_kitchen_eating |
| CodeLabEnter | ag_codelab_getin |
| CodeLabExcited | ag_codelab_excited |
| CodeLabExit | ag_codelab_getout |
| CodeLabFireTruck | ag_codelab_firetrucktimer_firetruck |
| CodeLabFrog | ag_codelab_frog_01 |
| CodeLabFrustrated | ag_codelab_frustrated |
| CodeLabGetInPos | ag_codelab_hotpotato_getin |
| CodeLabGhoul | ag_codelab_ghoulishcreeping_01 |
| CodeLabHappy | ag_codelab_happy |
| CodeLabHeadsUp | ag_codelab_heads_up |
| CodeLabHelium | ag_codelab_kitchen_helium |
| CodeLabHiccup | ag_codelab_kitchen_hiccups |
| CodeLabIDK | ag_codelab_idk |
| CodeLabIdle | ag_codelab_lightshow_idle |
| CodeLabLose | ag_codelab_hotpotato_lose |
| CodeLabNo | ag_codelab_no |
| CodeLabPartyTime | ag_codelab_lightshow_letsbegin |
| CodeLabRattleSnake | ag_codelab_rattle_snake_01 |
| CodeLabReactHappy | ag_codelab_magicfortuneteller_answer |
| CodeLabRooster | ag_codelab_rooster_01 |
| CodeLabScaredCozmo | ag_codelab_frightenedcozmo_01 |
| CodeLabScaryCozmo | ag_codelab_scarycozmo_01 |
| CodeLabSheep | ag_codelab_sheep_01 |
| CodeLabSleep | ag_codelab_sleep |
| CodeLabSneeze | ag_codelab_sneeze |
| CodeLabSquint1 | ag_codelab_squint01 |
| CodeLabSquint2 | ag_codelab_squint02 |
| CodeLabStaring | ag_codelab_staring_loop |
| CodeLabSurprise | ag_codelab_surprise |
| CodeLabTakaTaka | ag_codelab_tinyorchestra_takataka |
| CodeLabTapCube | ag_codelab_cubetap |
| CodeLabThinking | ag_codelab_thinking |
| CodeLabTiger | ag_codelab_tiger_01 |
| CodeLabTwitch | ag_codelab_twitch |
| CodeLabUnhappy | ag_codelab_unhappy |
| CodeLabVampire | ag_codelab_vampirebite_01 |
| CodeLabVictory | ag_codelab_victory |
| CodeLabWhee1 | ag_codelab_cozflies_whoa |
| CodeLabWhee2 | ag_codelab_cozflies_whaaa |
| CodeLabWhee3 | ag_codelab_cozflies_left |
| CodeLabWhee4 | ag_codelab_cozflies_right |
| CodeLabWhew | ag_codelab_cozflies_setdown |
| CodeLabWhoa | ag_codelab_cozflies_pickup |
| CodeLabWin | ag_codelab_hotpotato_win |
| CodeLabWondering | ag_codelab_valentine_thinking |
| CodeLabYes | ag_codelab_yes |
| CodeLabYuck | ag_codelab_kitchen_yucky |
| CodeLabZombie | ag_codelab_zombiecrawl_01 |
| ConnectWakeUp | ag_connectwakeup |
| ConnectWakeUp_SevereEnergy | ag_energy_wakeup |
| ConnectWakeUp_SevereRepair | ag_repair_severe_wakeup_01 |
| ComeHere_AlreadyHere | ag_vc_reaction_alreadyhere |
| ComeHere_SearchForFace | ag_vc_reaction_nofaceheardyou |
| ComeHere_SearchForFace_FoundFace | ag_vc_reaction_nofaceheardyou_getout |
| CozmoSaysGetIn | ag_cozmosays_app_getin |
| CozmoSaysGetOut | ag_cozmosays_app_getout |
| CozmoSaysSpeakGetInShort | ag_cozmosays_getin_short |
| CozmoSaysSpeakGetInMedium | ag_cozmosays_getin_medium |
| CozmoSaysSpeakGetInLong | ag_cozmosays_getin_long |
| CozmoSaysSpeakGetOutShort | ag_cozmosays_getout_short |
| CozmoSaysSpeakGetOutMedium | ag_cozmosays_getout_medium |
| CozmoSaysSpeakGetOutLong | ag_cozmosays_getout_long |
| CozmoSaysSpeakLoop | ag_cozmosays_speakloop |
| CozmoSaysBadWord | ag_cozmosays_badword |
| CozmoSaysIdle | ag_cozmosays_idle |
| CubeMovedSense | ag_reacttoblock_blockpickup_01 |
| CubeMovedUpset | ag_reacttoblock_blockgone_01 |
| CubePounceFake | ag_keepaway_fakeout |
| CubePounceLoseHand | ag_keepaway_losehand |
| CubePounceLoseRound | ag_cubepounce_loseround |
| CubePounceLoseSession | ag_keepaway_losegame |
| CubePouncePounceNormal | ag_keepaway_pounce |
| CubePouncePounceClose | ag_keepaway_pounce_mousetrap |
| CubePounceWinHand | ag_keepaway_winhand |
| CubePounceWinRound | ag_cubepounce_winround |
| CubePounceWinSession | ag_keepaway_wingame |
| CubePounceGetIn | ag_keepaway_getin_02 |
| CubePounceGetOut | ag_keepaway_getout |
| CubePounceGetReady | ag_keepaway_getready |
| CubePounceGetUnready | ag_keepaway_unready |
| CubePounceIdleLiftUp | ag_keepaway_idle |
| CubePounceIdleLiftDown | ag_keepaway_idleliftdown |
| DanceMambo | ag_dancing_mambo |
| DemoSpeedTapCozmoWin | ag_demo_win_01 |
| DemoSpeedTapCozmoLose | ag_demo_lose_01 |
| DizzyReactionHard | ag_dizzy_reaction_hard |
| DizzyReactionMedium | ag_dizzy_reaction_medium |
| DizzyReactionSoft | ag_dizzy_reaction_soft |
| DizzyShakeLoop | ag_dizzy_shake_loop |
| DizzyShakeStop | ag_dizzy_shake_stop |
| DizzyStillPickedUp | ag_dizzy_pickup |
| DriveEndAngry | ag_driving_upset_end |
| DriveEndDefault | ag_driving01_enddriving |
| DriveEndHappy | ag_play_needisfull_enddriving |
| DriveEndLaunch | ag_driving01_enddriving |
| DriveLoopAngry | ag_driving_upset_loop |
| DriveLoopDefault | ag_driving01_drivingloop |
| DriveLoopHappy | ag_play_needisfull_drivingloop |
| DriveLoopLaunch | ag_driving01_drivingloop |
| DriveStartAngry | ag_driving_upset_start |
| DriveStartDefault | ag_driving01_startdriving |
| DriveStartHappy | ag_play_needisfull_startdriving |
| DriveStartLaunch | ag_driving01_startdriving |
| DroneModeBackwardDrivingEnd | ag_explorer_drvback_end |
| DroneModeBackwardDrivingLoop | ag_explorer_drvback_loop |
| DroneModeBackwardDrivingStart | ag_explorer_drvback_start |
| DroneModeCliffEvent | ag_explorer_huh |
| DroneModeForwardDrivingEnd | ag_explorer_enddriving |
| DroneModeForwardDrivingLoop | ag_explorer_drivingloop |
| DroneModeForwardDrivingStart | ag_explorer_startdriving |
| DroneModeGetIn | ag_explorer_getin |
| DroneModeGetOut | ag_explorer_getout |
| DroneModeIdle | ag_explorer_idle |
| DroneModeKeepAlive | ag_explorer_keepalive |
| DroneModeTurboDrivingStart | ag_explorer_turbo |
| EarnedSparks | ag_sparking_earnsparks |
| FacePlantRoll | ag_reacttocliff_faceplantroll_01 |
| FacePlantRollArmUp | ag_reacttocliff_faceplantroll_armup_01 |
| FailedToRightFromFace | ag_reacttocliff_turtlerollfail_01 |
| FeedingAteFullEnough_Normal | ag_energy_eatingfullyfull |
| FeedingAteFullEnough_Severe | ag_energy_eatinggoodenough |
| FeedingAteNotFullEnough_Normal | ag_energy_eatingnotfull |
| FeedingAteNotFullEnough_Severe | ag_energy_eatingstillhungry |
| FeedingDrivingGetIn_Severe | ag_energy_drivegetin |
| FeedingDrivingGetOut_Severe | ag_energy_drivegetout |
| FeedingDrivingLoop_Severe | ag_energy_driveloop |
| FeedingPlaceLiftOnCube_Normal | ag_energy_liftoncubelvl1 |
| FeedingPlaceLiftOnCube_Severe | ag_energy_liftoncubelvl2 |
| FeedingIdleSearch_Normal | ag_energy_idle_l1_searchforcube |
| FeedingIdleSearch_Severe | ag_energy_idle_l2_searchforcube |
| FeedingIdleSearchForFaces_Normal | ag_energy_idle_01 |
| FeedingIdleSearchForFaces_Severe | ag_energy_idle_02_nohead |
| FeedingIdleWaitForFullCube_Normal | ag_energy_idle_01 |
| FeedingIdleWaitForFullCube_Severe | ag_energy_idlefeeding |
| FeedingIdleWaitForShake_Normal | ag_energy_idle_l1_searchforcube |
| FeedingIdleWaitForShake_Severe | ag_energy_idle_02 |
| FeedingIdleWaitForShakeNoHead_Severe | ag_energy_idle_02_nohead |
| FeedingInterrupted | ag_energy_interruptions |
| FeedingInterrupted_Severe | ag_energy_shortreact_lvl2 |
| FeedingSearchRequest | ag_energy_requestshortlvl1 |
| FeedingSearchRequest_Severe | ag_energy_requestshortlvl2 |
| FeedingSearchFailure | ag_energy_cubenotfound_01 |
| FeedingSearchFailure_Severe | ag_energy_cubenotfound_02 |
| FeedingReactToFullCube_Normal | ag_energy_cubetone |
| FeedingReactToFullCube_Severe | ag_energy_cubetonesevere |
| FeedingReactToSeeCube_Normal | ag_energy_cubedown |
| FeedingReactToSeeCube_Severe | ag_energy_cubedownsevere |
| FeedingReactToShake_Normal | ag_energy_cubeshake |
| FeedingReactToShake_Severe | ag_energy_cubeshakesevere |
| FistBumpIdle | ag_fistbump_idle |
| FistBumpRequestOnce | ag_fistbump_requestonce |
| FistBumpRequestRetry | ag_fistbump_requesttwice |
| FistBumpSuccess | ag_fistbump_success |
| FistBumpLeftHanging | ag_fistbump_fail |
| FlipDownFromBack | ag_reacttocliff_turtleroll_01 |
| FrustratedByFailure | ag_reacttoblock_frustrated |
| FrustratedByFailureMajor | ag_reacttoblock_frustrated |
| GameSetupGetIn | ag_gamesetup_getin |
| GameSetupGetOut | ag_gamesetup_getout |
| GameSetupIdle | ag_gamesetup_idle |
| GameSetupReaction | ag_gamesetup_reaction |
| GoToSleepGetIn | ag_gotosleep_getin |
| GoToSleepGetOut | ag_gotosleep_getout |
| GoToSleepOff | ag_gotosleep_off |
| GoToSleepSleeping | ag_gotosleep_sleeping |
| GuardDogBusted | ag_guarddog_getout_busted |
| GuardDogCubeDisconnect | ag_guarddog_interruption_cubedisconnect |
| GuardDogFakeout | ag_guarddog_fakeout |
| GuardDogInterruption | ag_guarddog_interruption |
| GuardDogPlayerSuccess | ag_guarddog_getout_playersucess |
| GuardDogPulse | ag_guarddog_pulse |
| GuardDogSettle | ag_guarddog_settle |
| GuardDogSleepLoop | ag_guarddog_sleeploop |
| GuardDogTimeout | ag_guarddog_getout_timeout |
| GuardDogTimeoutCubesTouched | ag_guarddog_getout_touched |
| GuardDogTimeoutCubesUntouched | ag_guarddog_getout_untouched |
| Hiccup | ag_hiccups |
| HiccupGetIn | ag_hiccup_getin |
| HiccupPlayerCure | ag_hiccup_playercure_getout |
| HiccupRobotOnBack | ag_hiccup_puton_bottom |
| HiccupRobotOnFace | ag_hiccup_puton_face |
| HiccupRobotPickedUp | ag_hiccup_player_pickup |
| HiccupSelfCure | ag_hiccup_selfcure_getout |
| HikingDrivingStart | ag_hiking_startdriving |
| HikingDrivingLoop | ag_hiking_drivingloop |
| HikingDrivingEnd | ag_hiking_enddriving |
| HikingIntro | ag_hiking_getin |
| HikingObserve | ag_hiking_observe |
| HikingInterestingEdgeThought | ag_hiking_interestingedgethought |
| HikingLookAround | ag_hiking_lookaround |
| HikingReactToEdge | ag_hiking_rtedge |
| HikingReactToNewArea | ag_hiking_rtnewarea |
| HikingSquintEnd | ag_hiking_edgesquintgetout |
| HikingSquintLoop | ag_hiking_edgesquintloop |
| HikingSquintStart | ag_hiking_edgesquintgetin |
| HikingReactToPossibleMarker | ag_hiking_rtpmarker |
| HikingWakeUpOffCharger | ag_hiking_getin |
| IdleOnCharger | ag_sleeploop |
| InteractWithFaceTrackingIdle | ag_pause_idle |
| InteractWithFacesInitialNamed | ag_freeplay_reacttoface_sayname |
| InteractWithFacesInitialUnnamed | ag_freeplay_reacttoface_unidentified |
| KnockOverEyes | ag_reacttoblock_focusedeyes |
| KnockOverFailure | ag_reacttoblock_3blocktower_upset |
| KnockOverGrabAttempt | ag_knockoverstack_grabattempt |
| KnockOverPreActionNamedFace | ag_freeplay_reacttoface_identified |
| KnockOverPreActionUnnamedFace | ag_freeplay_reacttoface_unidentified |
| KnockOverSuccess | ag_knockoverstack_success |
| LaserAcknowledge | ag_laser_react_01 |
| LaserDriveEnd | ag_pouncedriveend |
| LaserDriveLoop | ag_laserdriveloop |
| LaserDriveStart | ag_laserdrivestart |
| LaserFace | ag_pouncedriveface |
| LaserGetOut | ag_pouncedriveface_getout |
| LaserPounce | ag_pounceonmotionpounce |
| LookInPlaceForFacesBodyPause | ag_lookinplaceforfaces_bodymovepause |
| LookInPlaceForFacesHeadMovePause | ag_lookinplaceforfaces_headmovepauses |
| MajorFail | ag_majorfail |
| MajorWin | ag_majorwin |
| MeetCozmoGetIn | ag_meetcozmo_getin |
| MeetCozmoLookFaceGetIn | ag_meetcozmo_lookface_getin |
| MeetCozmoLookFaceGetOut | ag_meetcozmo_lookface_getout |
| MeetCozmoScanningIdle | ag_meetcozmo_lookface |
| MeetCozmoFirstEnrollmentSayName | ag_meetcozmo_sayname_01 |
| MeetCozmoFirstEnrollmentRepeatName | ag_meetcozmo_sayname_02 |
| MeetCozmoFirstEnrollmentCelebration | ag_meetcozmo_celebration |
| MeetCozmoReEnrollmentSayName | ag_meetcozmo_reenrollment_sayname |
| MeetCozmoRenameFaceSayName | ag_meetcozmo_reenrollment_sayname |
| MeetCozmoLookFaceInterrupt | ag_meetcozmo_interrupt |
| MemoryMatchPlayerWinHand | ag_memorymatch_successhand_player |
| MemoryMatchPlayerWinHandLong | ag_memorymatch_playersuccesshand_reaction |
| MemoryMatchPlayerWinHandSolo | ag_memorymatch_successhand_player |
| MemoryMatchPlayerLoseHand | ag_memorymatch_failhand_player_01 |
| MemoryMatchPlayerLoseHandSolo | ag_memorymatch_solo_failhand_player |
| MemoryMatchCozmoWinHand | ag_memorymatch_successhand_cozmo |
| MemoryMatchCozmoLoseHand | ag_memorymatch_failhand_cozmo |
| MemoryMatchCozmoWinGame | ag_memorymatch_successgame_cozmo |
| MemoryMatchPlayerWinGame | ag_memorymatch_failgame_cozmo |
| MemoryMatchSoloGameOver | ag_memorymatch_solo_successgame_player |
| MemoryMatchReactToPattern | ag_memorymatch_solo_reacttopattern |
| MemoryMatchReactToPatternSolo | ag_memorymatch_cozmo_end_listen |
| MemoryMatchPointCenter | ag_memorymatch_point_center |
| MemoryMatchPointLeftBig | ag_memorymatch_point_bigleft |
| MemoryMatchPointLeftSmall | ag_memorymatch_point_smallleft |
| MemoryMatchPointRightBig | ag_memorymatch_point_bigright |
| MemoryMatchPointRightSmall | ag_memorymatch_point_smallright |
| MemoryMatchPointCenterFast | ag_memorymatch_point_fast_center |
| MemoryMatchPointLeftBigFast | ag_memorymatch_point_fast_bigleft |
| MemoryMatchPointLeftSmallFast | ag_memorymatch_point_fast_smallleft |
| MemoryMatchPointRightBigFast | ag_memorymatch_point_fast_bigright |
| MemoryMatchPointRightSmallFast | ag_memorymatch_point_fast_smallright |
| MemoryMatchCozmoGetOut | ag_memorymatch_getout |
| MemoryMatchCozmoFollowTapsSoundOnly | ag_memorymatch_point_player |
| NamedFaceInitialGreeting | ag_greeting_happy |
| NeedsMildLowEnergyRequest | ag_energy_request |
| NeedsMildLowPlayRequest | ag_play_requestplay_level1_01 |
| NeedsMildLowRepairRequest | ag_repair_reaction_01 |
| NeedsSevereLowEnergyCliffReact | ag_energy_reacttocliff_lvl2 |
| NeedsSevereLowEnergyDrivingEnd | ag_energy_drivegetout |
| NeedsSevereLowEnergyDrivingLoop | ag_energy_driveloop |
| NeedsSevereLowEnergyDrivingStart | ag_energy_drivegetin |
| NeedsSevereLowEnergyForceGetOut | ag_energy_getout |
| NeedsSevereLowEnergyGetIn | ag_energy_getin |
| NeedsSevereLowEnergyIdle | ag_energy_idle_02 |
| NeedsSevereLowEnergyRequest | ag_energy_requestsevere |
| NeedsSevereLowEnergySlopeReact | ag_energy_stuckonblock_lvl2 |
| NeedsSevereLowPlayForceGetOut | ag_play_getout |
| NeedsSevereLowPlayGetIn | ag_play_getin |
| NeedsSevereLowPlayRequest | ag_play_requestplay_level2_01 |
| NeedsSevereLowRepairCliffReact | ag_repair_severe_interruptions_edge |
| NeedsSevereLowRepairDrivingEnd | ag_repair_severe_driving_end_01 |
| NeedsSevereLowRepairDrivingLoop | ag_repair_severe_driving_loop_01 |
| NeedsSevereLowRepairDrivingStart | ag_repair_severe_driving_start_01 |
| NeedsSevereLowRepairForceGetOut | ag_repair_severe_getout_01 |
| NeedsSevereLowRepairGetIn | ag_repair_severe_getin_01 |
| NeedsSevereLowRepairIdle | ag_repair_severe_idle_01 |
| NeedsSevereLowRepairRequest | ag_repair_severe_reaction_01 |
| NeedsSevereLowRepairSlopeReact | ag_repair_severe_interruptions_stuckoncube |
| NeutralFace | ag_neutral_face |
| NothingToDoBoredIdle | ag_hiking_lookaround |
| NothingToDoBoredIntro | ag_bored |
| NothingToDoBoredEvent | ag_bored_event |
| NothingToDoBoredOutro | ag_bored_getout |
| OnLearnedPlayerName | ag_freeplay_reacttoface_longname |
| OnSawNewNamedFace | ag_interactfaces_enrolled |
| OnSawNewUnnamedFace | ag_interactfaces_unenrolled |
| OnSawOldNamedFace | ag_interactfaces_enrolled |
| OnSawOldUnnamedFace | ag_interactfaces_unenrolled |
| OnSpeedtapCozmoConfirm | ag_speedtap_tap |
| OnSpeedtapFakeout | ag_speedtap_fake |
| OnSpeedtapGameCozmoWinHighIntensity | ag_speedtap_wingame_intensity03 |
| OnSpeedtapGameCozmoWinLowIntensity | ag_speedtap_wingame_intensity02 |
| OnSpeedtapGamePlayerWinHighIntensity | ag_speedtap_losegame_intensity03 |
| OnSpeedtapGamePlayerWinLowIntensity | ag_speedtap_losegame_intensity02 |
| OnSpeedtapGetOut | ag_speedtap_getout |
| OnSpeedtapHandCozmoWin | ag_speedtap_winhand |
| OnSpeedtapHandPlayerWin | ag_speedtap_losehand |
| OnSpeedtapIdle | ag_speedtap_peek |
| OnSpeedtapRoundCozmoWinHighIntensity | ag_speedtap_winround_intensity02 |
| OnSpeedtapRoundCozmoWinLowIntensity | ag_speedtap_winround_intensity01 |
| OnSpeedtapRoundPlayerWinHighIntensity | ag_speedtap_loseround_intensity02 |
| OnSpeedtapRoundPlayerWinLowIntensity | ag_speedtap_loseround_intensity01 |
| OnSpeedtapTap | ag_speedtap_tap |
| OnWaitForCubesMinigameSetup | ag_speedtap_wait |
| OnWiggle | ag_faceenrollment_wiggle |
| OnboardingPreBirth | ag_launch_backpackidle |
| OnboardingBirth | ag_launch_firsttimewakeup |
| OnboardingDriveStart | ag_launch_reacttocube_startdriving |
| OnboardingDriveLoop | ag_launch_reacttocube_drivingloop |
| OnboardingDriveEnd | ag_launch_reacttocube_enddriving |
| OnboardingEyesOn | ag_launch_eyeson |
| OnboardingIdle | ag_launch_idle_01 |
| OnboardingIdleEnergy | ag_launch_energy_idle_01 |
| OnboardingIdlePlay | ag_launch_play_idle_01 |
| OnboardingIdleRepair | ag_launch_repair_idle_01 |
| OnboardingHelloPlayer | ag_launch_firsttimewakeup_helloplayer |
| OnboardingHelloWorld | ag_launch_firsttimewakeup_helloworld |
| OnboardingReactToFace | ag_reacttonewblock |
| OnboardingReactToCube | ag_launch_reacttocube |
| OnboardingDiscoverCube | ag_launch_cubediscovery |
| OnboardingReactToCubePutDown | ag_launch_reacttoputdown |
| OnboardingCubeDockFail | ag_requestgamedrivefail |
| OnboardingInteractWithCube | ag_launch_reacttocubepickup |
| OnboardingSoundOnlyLiftEffortPickup | ag_launch_lifteffortpickup |
| OnboardingSoundOnlyLiftEffortPlaceLow | ag_launch_lifteffortplacelow |
| OnboardingGetOut | ag_launch_reacttonextscreen |
| OnboardingWakeUpDriveOffCharger | ag_launch_altwakeup_01 |
| PeekABooGetIn | ag_peekaboo_getin |
| PeekABooGetOutHappy | ag_peekaboo_successfulgetout |
| PeekABooGetOutSad | ag_peekaboo_failuregetout |
| PeekABooHighIntensity | ag_peekaboo_requestthrice |
| PeekABooIdle | ag_peekaboo_idles |
| PeekABooLowIntensity | ag_peekaboo_requestonce |
| PeekABooMedIntensity | ag_peekaboo_requesttwice |
| PeekABooNoUserInteraction | ag_peekaboo_fail |
| PeekABooShort | ag_peekaboo_requestshort |
| PeekABooSurprised | ag_peekaboo_success |
| PetDetectionCat | ag_petdetection_cat |
| PetDetectionDog | ag_petdetection_dog |
| PetDetectionShort | ag_petdetection_shortreaction |
| PetDetectionShort_Cat | ag_petdetection_shortcat |
| PetDetectionShort_Dog | ag_petdetection_shortdog |
| PetDetectionSneeze | ag_petdetection_misc |
| PickupHelperPreActionNamedFace | ag_freeplay_reacttoface_identified |
| PickupHelperPreActionUnnamedFace | ag_freeplay_reacttoface_unidentified |
| PlacedOnCharger | ag_reacttocharger |
| PopAWheelieInitial | ag_rollcube_initial |
| PopAWheeliePreActionNamedFace | ag_freeplay_reacttoface_identified |
| PopAWheeliePreActionUnnamedFace | ag_freeplay_reacttoface_unidentified |
| PopAWheelieRealign | ag_rollcube_realign |
| PopAWheelieRetry | ag_rollcube_retry |
| PounceDriveEnd | ag_pouncedriveend |
| PounceDriveLoop | ag_pouncedriveloop |
| PounceDriveStart | ag_pouncedrivestart |
| PounceFace | ag_pouncedriveface |
| PounceFail | ag_pounceonmotionfail |
| PounceGetOut | ag_pouncedriveface_getout |
| PounceInitial | ag_pouncewarninginitial |
| PouncePounce | ag_pounceonmotionpounce |
| PounceSuccess | ag_pounceonmotionsuccess |
| PutDownBlockKeepAlive | ag_lookatface_keepalive |
| PutDownBlockPutDown | ag_putdownblock |
| ReactToBlockPickupSuccess | ag_pickupcube_success |
| ReactToBlockRetryPickup | ag_rollcube_retry |
| ReactToCliff | ag_reacttocliff_edge |
| ReactToFalling | ag_repair_react_fall |
| ReactToImpact | ag_repair_react_hit_01 |
| ReactToObstacle | ag_reacttocliff_huh_01 |
| ReactToNewBlockAsk | ag_askforblock |
| ReactToNewBlockBig | ag_reacttonewblock |
| ReactToNewBlockSmall | ag_reacttonewblockonground |
| ReactToOnLeftSide | ag_reacttocliff_stuckleftside_01 |
| ReactToOnRightSide | ag_reacttocliff_stuckrightside_01 |
| ReactToPerchedOnBlock | ag_reacttoblock_stuckonblock |
| ReactToPickup | ag_reacttocliff_pickup |
| ReactToPokeReaction | ag_pokereaction |
| ReactToPokeStartled | ag_pokestartled |
| ReactToCliffDetectorStop | ag_reacttocliff_huh_01 |
| ReactToUnexpectedMovement | ag_reacttostop |
| ReactToUnexpectedMovement_Severe_Energy | ag_energy_reacttostop_lvl2 |
| ReactToUnexpectedMovement_Severe_Repair | ag_repair_severe_reacttostop |
| RepairFailMild | ag_repair_mild_fix_fail_01 |
| RepairFailSevere | ag_repair_severe_fix_fail_01 |
| RepairFixMildGetIn | ag_repair_fix_getin_01 |
| RepairFixMildGetOut | ag_repair_fix_getout_01 |
| RepairFixMildGetReady | ag_repair_fix_getready_01 |
| RepairFixMildHeadDown | ag_repair_fix_head_down_01 |
| RepairFixMildHeadUp | ag_repair_fix_head_up_01 |
| RepairFixMildIdle | ag_repair_fix_idle_01 |
| RepairFixMildLiftDown | ag_repair_fix_lift_down_01 |
| RepairFixMildLiftUp | ag_repair_fix_lift_up_01 |
| RepairFixMildLowerLift | ag_repair_fix_lowerlift_01 |
| RepairFixMildRaiseLift | ag_repair_fix_raiselift_01 |
| RepairFixMildRoundReact | ag_repair_fix_roundreact_01 |
| RepairFixMildWheelsBack | ag_repair_fix_wheels_back_01 |
| RepairFixMildWheelsForward | ag_repair_fix_wheels_forward_01 |
| RepairFixSevereGetIn | ag_repair_severe_fix_getin_01 |
| RepairFixSevereGetOut | ag_repair_severe_fix_getout_01 |
| RepairFixSevereGetReady | ag_repair_severe_fix_getready_01 |
| RepairFixSevereHeadDown | ag_repair_severe_fix_head_down_01 |
| RepairFixSevereHeadUp | ag_repair_severe_fix_head_up_01 |
| RepairFixSevereIdle | ag_repair_severe_fix_idle_01 |
| RepairFixSevereLiftDown | ag_repair_severe_fix_lift_down_01 |
| RepairFixSevereLiftUp | ag_repair_severe_fix_lift_up_01 |
| RepairFixSevereLowerLift | ag_repair_severe_fix_lowerlift_01 |
| RepairFixSevereRaiseLift | ag_repair_severe_fix_raiselift_01 |
| RepairFixSevereRoundReact | ag_repair_severe_fix_roundreaction_01 |
| RepairFixSevereWheelsBack | ag_repair_severe_fix_wheels_back_01 |
| RepairFixSevereWheelsForward | ag_repair_severe_fix_wheels_forward_01 |
| RepairIdleFullyRepaired | ag_repair_fix_idle_fullyfull_01 |
| RepairPartRepaired_Head_Mild | ag_repair_mild_fix_head |
| RepairPartRepaired_Lift_Mild | ag_repair_mild_fix_lift |
| RepairPartRepaired_Tread_Mild | ag_repair_mild_fix_tread |
| RequestGameInterrupt | ag_requesttoplay_huh_01 |
| RequestGameKeepAwayInitial0 | ag_rtpkeepaway_ideatoplay |
| RequestGameKeepAwayInitial1 | ag_rtpkeepaway_ideatoplay |
| RequestGameKeepAwayPreDrive0 | ag_rtpkeepaway_reacttocube |
| RequestGameKeepAwayPreDrive1 | ag_rtpkeepaway_reacttocube |
| RequestGameKeepAwayRequest0 | ag_rtpkeepaway_askforgame |
| RequestGameKeepAwayRequest1 | ag_rtpkeepaway_askforgame |
| RequestGameKeepAwayIdle0 | ag_rtpkeepaway_idle |
| RequestGameKeepAwayIdle1 | ag_rtpkeepaway_idle |
| RequestGameKeepAwayDeny0 | ag_rtpkeepaway_playerno |
| RequestGameKeepAwayDeny1 | ag_rtpkeepaway_playerno |
| RequestGameKeepAwayAccept0 | ag_rtpkeepaway_playeryes |
| RequestGameKeepAwayAccept1 | ag_rtpkeepaway_playeryes |
| RequestGameMemoryMatchIdle0 | ag_memorymatch_idle |
| RequestGameMemoryMatchIdle1 | ag_memorymatch_idle |
| RequestGameMemoryMatchDeny0 | ag_rtpmemorymatch_no |
| RequestGameMemoryMatchDeny1 | ag_rtpmemorymatch_no |
| RequestGameMemoryMatchAccept0 | ag_rtpmemorymatch_yes |
| RequestGameMemoryMatchAccept1 | ag_rtpmemorymatch_yes |
| RequestGameMemoryMatchInitial0 | ag_rtpmemorymatch_request |
| RequestGameMemoryMatchInitial1 | ag_rtpmemorymatch_request |
| RequestGameMemoryMatchPreDrive0 | ag_requestgame_speedtap_predrive |
| RequestGameMemoryMatchPreDrive1 | ag_requestgame_speedtap_predrive |
| RequestGameMemoryMatchRequest0 | ag_rtpmemorymatch_request |
| RequestGameMemoryMatchRequest1 | ag_rtpmemorymatch_request |
| RequestGamePickupFail | ag_requestgamepickupfail |
| RequestGameSpeedTapDeny0 | ag_requestgame_speedtap_deny |
| RequestGameSpeedTapDeny1 | ag_requestgame_speedtap_deny |
| RequestGameSpeedTapInitial0 | ag_requestgame_speedtap_initial |
| RequestGameSpeedTapInitial1 | ag_requestgame_speedtap_initial |
| RequestGameSpeedTapPreDrive0 | ag_requestgame_speedtap_predrive |
| RequestGameSpeedTapPreDrive1 | ag_requestgame_speedtap_predrive |
| RequestGameSpeedTapRequest0 | ag_requestgame_speedtap_request |
| RequestGameSpeedTapRequest1 | ag_requestgame_speedtap_request |
| RequestGameSpeedTapIdle0 | ag_speedtap_wait |
| RequestGameSpeedTapIdle1 | ag_speedtap_wait |
| RequestGameSpeedTapAccept0 | ag_requestgame_confirm |
| RequestGameSpeedTapAccept1 | ag_requestgame_confirm |
| RollBlockInitial | ag_rollcube_initial |
| RollBlockPreActionNamedFace | ag_freeplay_reacttoface_identified |
| RollBlockPreActionUnnamedFace | ag_freeplay_reacttoface_unidentified |
| RollBlockPutDown | ag_putdownblock |
| RollBlockRealign | ag_rollcube_realign |
| RollBlockRetry | ag_rollcube_retry |
| RollBlockSuccess | ag_rollcube_success |
| SdkTextToSpeech | ag_sdk_speak |
| Shiver | ag_shiver |
| Shocked | ag_shocked |
| Singing_80bpm | ag_cozmosings_80bpm |
| Singing_100bpm | ag_cozmosings_100bpm |
| Singing_120bpm | ag_cozmosings_120bpm |
| Singing_GetIn | ag_cozmosings_getin |
| Singing_GetOut | ag_cozmosings_getout |
| Sleeping | ag_sleeping |
| SoftSparkUpgradeLift | ag_upgrade_lift |
| SoftSparkUpgradeTracks | ag_upgrade_tracks |
| SoundOnlyLiftEffortPickup | ag_lifteffortpickup |
| SoundOnlyLiftEffortPlaceHigh | ag_lifteffortplacehigh |
| SoundOnlyLiftEffortPlaceLow | ag_lifteffortplacelow |
| SoundOnlyLiftEffortPlaceRoll | ag_lifteffortroll |
| SoundOnlyRamIntoBlock | ag_reacttoblock_audioblockcrash |
| SoundOnlyTurnSmall | ag_soundonlyturnsmall |
| SparkDrivingLoop | ag_sparking_driving_loop |
| SparkDrivingStart | ag_sparking_driving_start |
| SparkDrivingStop | ag_sparking_driving_stop |
| SparkFailure | ag_sparking_fail |
| SparkGetIn | ag_sparking_getin |
| SparkGetOut | ag_sparking_getout |
| SparkIdle | ag_sparking_idle |
| SparkPickupInitialCubeReaction | ag_reacttoblock_react_short |
| SparkPickupFinalCubeReaction | ag_pickupcube_success |
| SparkSuccess | ag_sparking_success |
| SpeedTapDrivingEnd | ag_speedtap_enddriving |
| SpeedTapDrivingLoop | ag_speedtap_drivingloop |
| SpeedTapDrivingStart | ag_speedtap_startdriving |
| StackBlocksSuccess | ag_stackcube_success |
| StartSleeping | ag_startsleeping |
| SuccessfulWheelie | ag_reacttocliff_wheelie_01 |
| Surprise | ag_surprise |
| TurtleRoll | ag_reacttocliff_turtleroll_01 |
| UnitTestAnim | ag_askforblock |
| VC_Alrighty | ag_vc_alrighty |
| VC_HowAreYouDoing_AllGood | ag_vc_reaction_feeling_good_01 |
| VC_Listening | ag_vc_listening |
| VC_LookDownForLaser | ag_vc_laser_lookdown |
| VC_LookDownNoLaser | ag_explorer_huh |
| VC_NoFollowupCommand_NoFace | ag_vc_reaction_whatwasthat |
| VC_NoFollowupCommand_WithFace | ag_vc_reaction_yesfaceheardyou |
| VC_Refuse_energy | ag_vc_refuse_energy_01 |
| VC_Refuse_repair | ag_vc_refuse_repair_01 |
| VC_Refuse_sparks | ag_vc_refuse_nosparks_01 |
| VC_StartledWakeup | ag_vc_startledwakeup_01 |
| WaitOnSideLoop | ag_reacttocliff_wait |
| WorkoutPostLift_highEnergy | ag_workout_highenergy_getready |
| WorkoutPostLift_lowEnergy | ag_workout_lowenergy_getready |
| WorkoutPostLift_mediumEnergy | ag_workout_mediumenergy_getready |
| WorkoutPreLift_highEnergy | ag_workout_highenergy_getin |
| WorkoutPreLift_lowEnergy | ag_workout_lowenergy_getin |
| WorkoutPreLift_mediumEnergy | ag_workout_mediumenergy_getin |
| WorkoutPutDown_highEnergy | ag_workout_highenergy_getout |
| WorkoutPutDown_lowEnergy | ag_workout_lowenergy_getout |
| WorkoutPutDown_lowEnergy_simple | ag_workout_lowenergy_getout_02 |
| WorkoutPutDown_mediumEnergy | ag_workout_mediumenergy_getout |
| WorkoutStrongLift_highEnergy | ag_workout_highenergy_strong |
| WorkoutStrongLift_lowEnergy | ag_workout_lowenergy_strong |
| WorkoutStrongLift_mediumEnergy | ag_workout_mediumenergy_strong |
| WorkoutTransition_highEnergy | ag_workout_highenergy_trans |
| WorkoutTransition_lowEnergy | ag_workout_lowenergy_trans |
| WorkoutTransition_mediumEnergy | ag_workout_mediumenergy_trans |
| WorkoutWeakLift_highEnergy | ag_workout_highenergy_weak |
| WorkoutWeakLift_lowEnergy | ag_workout_lowenergy_weak |
| WorkoutWeakLift_mediumEnergy | ag_workout_mediumenergy_weak |

## Evidence limits

All tables are configuration-derived. The animation index includes triggers shared with other activities. Eligibility, native internal state, unlocks and sensor data determine reachability. Exact acoustic reproduction, physical timing, stock tie-breaking, charger performance and every real-world interruption sequence remain unverified.

## Named audio events in the animation timelines

Joined by numeric event ID against the Event sections in the Wwise bank listings. Counts refer to distinct timelines across the full catalog, including shared and non-Freeplay clips. The timestamp of each event is in the linked reaction catalog.

| Event ID | Bank event | Timelines | Example animation |
|---:|---|---:|---|
| 2079303 | Play__Robot_Vo__GP_Shared_Humph | 1 | anim_pyramid_reacttocube_frustrated_high_01 |
| 9918389 | Play__Robot_VO__Sparked_Workout_Break_Lift_Struggle | 3 | anim_energy_eat_03 |
| 25316626 | Play__Robot_Sfx__Srv_Sad_Long | 7 | anim_energy_requestlvltwo_01 |
| 35665907 | Play__Robot_Vo__Shared_Suspicious_Short | 7 | anim_gif_idk_01 |
| 62303530 | Play__Robot_SFX__Bored_Pendulum | 1 | anim_bored_event_02 |
| 67470328 | Play__Robot_VO__Shared_Wake_Up_2 | 2 | anim_gotosleep_getout_02 |
| 67470329 | Play__Robot_VO__Shared_Wake_Up_3 | 2 | anim_gotosleep_getout_03 |
| 67470331 | Play__Robot_VO__Shared_Wake_Up_1 | 2 | anim_gotosleep_getout_01 |
| 67470334 | Play__Robot_VO__Shared_Wake_Up_4 | 2 | anim_gotosleep_getout_04 |
| 69470719 | Play__Robot_Vo__Shared_Sad | 8 | anim_fistbump_fail_01 |
| 80309779 | Play__Dev_Robot__Tone_150_Frames | 1 | anim_qa_sync_5sec |
| 105427450 | Play__Robot_Sfx__Scrn_Angry_Short | 31 | anim_bored_event_04 |
| 105551732 | Play__Robot_Sfx__Srv_Happy_Short | 10 | anim_codelab_chicken_01 |
| 124760265 | Play__Robot_Vo__Onboarding_Cube_Lifted_React_Whoa | 1 | anim_launch_reacttocubepickup |
| 135679235 | Stop__Robot_SFX__Scrn_Angry_Loop_stop | 1 | anim_pyramid_reacttocube_frustrated_high_01 |
| 141017286 | Stop__Robot_VO__Shared_Frantic_Muttering_Loop_Stop | 2 | anim_guarddog_getout_playersucess_01 |
| 141123577 | Play__Robot_VO__GP_CS_Cuss_Squint | 9 | anim_cozmosays_badword_01 |
| 157449021 | Stop__Robot_SFX__Srv_Curious_Loop_Stop | 1 | anim_reacttocliff_turtleroll_05 |
| 174359366 | Play__Robot_VO__Shared_Happy_Long | 31 | anim_cozmosings_getout_01 |
| 180669663 | Play__Robot_VO__React_Stuck_Turtle_Roll_Ninja | 1 | anim_reacttocliff_turtleroll_06 |
| 188399711 | Play__Robot_VO__QA_React_Pickup_Angry_2 | 1 | anim_factory_audio_test_01 |
| 200619089 | Stop__Robot_SFX__Nurture_Feeding_Severe_Slurp_1 | 2 | anim_energy_eat_03 |
| 229901416 | Play__Robot_VO__Nurture_Repair_Severe_Sad_Small | 10 | anim_repair_react_stop_01 |
| 236752857 | Play__Robot_VO__Codelab_Animals_Chicken | 4 | anim_codelab_chicken_01 |
| 237432456 | Play__Robot_Vo__Shared_Inhale | 7 | anim_codelab_duck_01 |
| 246308348 | Play__Robot_Vo__Shared_Wake_Up_P2 | 3 | anim_bored_getout_02 |
| 246308351 | Play__Robot_Vo__Shared_Wake_Up_P1 | 1 | anim_launch_wakeup_01 |
| 247758371 | Play__Robot_Vo__GP_Shared_Lose_Throw_Cube | 4 | anim_guarddog_getout_busted_01 |
| 254819395 | Play__Robot_Vo__Shared_Align_Grunt | 8 | anim_hiking_driving_start_01 |
| 288653930 | Play__Robot_VO__Shared_Pounce_04 | 2 | anim_energy_eat_lvl1_09 |
| 288653932 | Play__Robot_VO__Shared_Pounce_02 | 1 | anim_pounce_02 |
| 288653933 | Play__Robot_VO__Shared_Pounce_03 | 1 | anim_pounce_03 |
| 291687249 | Play__Robot_Vo__GP_Shared_Lose_Surprised_Short | 10 | anim_energy_eat_04 |
| 297407534 | Play__Robot_Vo__Shared_Fussy_Short | 5 | anim_bored_event_04 |
| 302804072 | Play__Robot_Sfx__Scrn_Happy | 208 | anim_codelab_123go |
| 321678609 | Play__Robot_SFX__Nurture_Feeding_Slurp_Fail | 2 | anim_energy_eat_lvl1_07 |
| 327662522 | Play__Robot_Vo__Shared_Disappointed_Short | 10 | anim_memorymatch_solo_failhand_player_01 |
| 342573130 | Play__Dev_Robot__Tone_30_Frames | 4 | anim_qa_sync_3_30_30 |
| 361519622 | Play__Robot_Vo__GP_Shared_Lose_Look_Up | 2 | anim_keepaway_fakeout_02 |
| 403916659 | Play__Robot_Vo__GP_Explorer_Drive_Start_Turbo | 7 | anim_explorer_driving01_turbo_01 |
| 412109486 | Play__Robot_Vo__Shared_Bored_Sigh_Long | 8 | anim_bored_event_01 |
| 420891483 | Play__Robot_Vo__GP_Shared_Lose_Level_1 | 3 | anim_peekaboo_failgetout_01 |
| 430910432 | Play__Robot_Vo__GP_Shared_Win_Level_1 | 5 | anim_dancing_mambo_01 |
| 430910435 | Play__Robot_Vo__GP_Shared_Win_Level_2 | 4 | anim_keepaway_winhand_01 |
| 444948971 | Play__Robot_Vo__Word_Quick_Tap | 1 | anim_speedtap_findsplayer_01 |
| 448600270 | Play__Robot_VO__GP_CS_Thinking_Medium | 8 | anim_cozmosays_getin_medium_01 |
| 456773531 | Play__Robot_SFX__QA_Scrn_Angry_Long | 1 | anim_factory_audio_test_01 |
| 460388526 | Play__Robot_VO__Nurture_Play_Drive | 1 | anim_play_driving_start_01 |
| 497722646 | Play__Robot_VO__Dizzy_Shakeout | 6 | anim_codelab_kitchen_eating_01 |
| 499154038 | Play__Robot_VO__Shared_Hiccup_Big | 4 | anim_hiccup_faceplant_01 |
| 501972637 | Play__Robot_VO__Pet_Detection_Sneeze | 4 | anim_petdetection_misc_01 |
| 530263530 | Play__Robot_VO__Dizzy_React_Medium_02 | 1 | anim_dizzy_reaction_medium_02 |
| 543301532 | Play__Robot_Vo__GP_Shared_Fakeout | 3 | anim_repair_react_fall_01 |
| 562004976 | Play__Dev_Robot__Tone_10_Frames | 1 | anim_qa_sync_5_10_50 |
| 580622593 | Play__Robot_SFX__Scrn_Glitch | 5 | anim_repair_severe_fix_getin_01 |
| 583294374 | Play__Robot_VO__Word_Play_Level_2 | 1 | anim_play_requestplay_level2_01 |
| 593425994 | Play__Robot_VO__Pet_Detection_Sneeze_Shake | 4 | anim_petdetection_misc_01 |
| 622779059 | Play__Robot_Vo__Shared_Angry_Short | 1 | anim_pounce_fail_02 |
| 624174194 | Play__Robot_VO__GP_MM_Pattern_Struggle_Focused | 1 | anim_memorymatch_reacttopattern_struggle_01 |
| 629947316 | Play__Robot_VO__Pet_Detection_Cat_Meow | 8 | anim_codelab_lion_01 |
| 647697450 | Play__Robot_VO__Nurture_Repair_Up | 3 | anim_repair_fix_head_up_01 |
| 654990394 | Play__Robot_Vo__Shared_Snore | 3 | anim_gotosleep_sleeping_01 |
| 668351040 | Play__Robot_SFX__Effort_Long | 5 | anim_energy_eat_lvl1_08 |
| 668634652 | Play__Robot_Vo__Placeholder | 1 | anim_factory_audio_test_01 |
| 703918424 | Play__Robot_Vo__React_Pickup_Angry_P2 | 2 | anim_dizzy_pickup_02 |
| 703918427 | Play__Robot_Vo__React_Pickup_Angry_P1 | 2 | anim_dizzy_pickup_02 |
| 717035989 | Play__Robot_Vo__Shared_Raspberry | 2 | anim_keepaway_fakeout_01 |
| 724172172 | Play__Robot_SFX__Nurture_Feeding_Slurp_End | 2 | anim_energy_eat_02 |
| 726115194 | Play__Robot_VO__GP_CS_Thinking_Long_Got_It | 4 | anim_cozmosays_getin_long_01 |
| 740915407 | Play__Robot_Vo__Word_Cube_Neutral | 2 | anim_react2block_02 |
| 743962600 | Play__Robot_VO__Word_Cat | 16 | anim_codelab_lion_01 |
| 746725306 | Play__Robot_Vo__GP_Explorer_Drive_Start | 14 | anim_explorer_driving01_start_01 |
| 751598833 | Play__Robot_Vo__Shared_Bored_Look_Side | 5 | anim_bored_event_01 |
| 760592175 | Play__Robot_VO__QA_Shared_Hiccup_Big | 1 | anim_factory_audio_test_01 |
| 771536042 | Play__Robot_SFX__Spark_Launch | 1 | anim_sparking_getin_01 |
| 771576844 | Play__Robot_Vo__GP_Shared_Win_Wow_Short | 5 | anim_memorymatch_failgame_player_03 |
| 775385813 | Play__Robot_Sfx__Scrn_Sad_Single | 9 | anim_dizzy_reaction_hard_01 |
| 777096763 | Play__Robot_VO__Dizzy_Loop_Play | 1 | anim_dizzy_shake_loop_01 |
| 781027234 | Play__Robot_VO__Shared_Wake_Up_Snort | 4 | anim_gotosleep_getout_02 |
| 809545185 | Stop__Robot_SFX__Effort_Long_Stop | 2 | anim_workout_lowenergy_strong_01 |
| 819632272 | Play__Robot_VO__Cozmo_Singing_100bpm | 1 | anim_cozmosings_100_song_01 |
| 821905486 | Play__Robot_Vo__GP_Explorer_GetIn | 1 | anim_explorer_getin_01 |
| 835476802 | Play__Robot_VO__Sparked_Workout_Lift_Fail_Struggle | 1 | anim_workout_lowenergy_trans_01 |
| 843495306 | Play__Robot_VO__Word_Dog | 12 | anim_petdetection_dog_01 |
| 844374444 | Play__Robot_Vo__Shared_Suspicious | 2 | anim_keepaway_fakeout_01 |
| 876073127 | Play__Robot_Vo__GP_Shared_Lose_Fit_Short | 5 | anim_keepaway_losehand_01 |
| 878427920 | Play__Robot_VO__Codelab_Halloween_Vampire | 1 | anim_codelab_vampirebite_01 |
| 888370506 | Play__Robot_Vo__GP_Keepaway_Fakeout_Pounce_Scare | 1 | anim_keepaway_fakeout_05 |
| 900238575 | Play__Robot_VO__GP_MM_Pattern_Turn_Big | 9 | anim_memorymatch_pointbigleft_01 |
| 916426147 | Play__Robot_VO__QA_Pet_Detection_Dog_Howl | 1 | anim_factory_audio_test_01 |
| 919083726 | Play__Robot_VO__Word_Speedtap_Request | 1 | anim_speedtap_ask2play_01 |
| 927173192 | Play__Robot_VO__Sing_Getin_03_1 | 1 | anim_cozmosings_getin_03 |
| 927173195 | Play__Robot_VO__Sing_Getin_03_2 | 1 | anim_cozmosings_getin_03 |
| 928871515 | Play__Robot_VO__GP_MM_Pattern_Turn_Short | 15 | anim_memorymatch_pointcenter_01 |
| 943980464 | Play__Robot_Vo__GP_Shared_Win_Short | 7 | anim_fistbump_success_02 |
| 954550705 | Play__Robot_VO__Shared_Upgrade_Surprised | 6 | anim_hiccup_playercure_pickupreact |
| 971875003 | Play__Robot_VO__Codelab_Animals_Elephant | 1 | anim_codelab_elephant_01 |
| 974094096 | Play__Robot_Sfx__Srv_Curious_Short | 28 | anim_codelab_frog_01 |
| 992526618 | Play__Robot_VO__Codelab_Conducting | 2 | anim_codelab_tinyorchestra_conducting |
| 996340039 | Play__Robot_VO__Nurture_Energy_Relief | 4 | anim_codelab_kitchen_eating_01 |
| 1034417959 | Play__Dev_Robot__Tone_1k_5sec | 1 | anim_factory_audio_test_02 |
| 1066816362 | Play__Robot_VO__Shared_Happy_Short | 15 | anim_cozmosings_getin_03 |
| 1083767857 | Play__Robot_VO__Pet_Detection_Howl | 4 | anim_petdetection_dog_01 |
| 1084850966 | Stop__Robot_VO__Sparked_Workout_Lift_Fail_Struggle_Longest_Stop | 3 | anim_workout_lowenergy_getout_02 |
| 1089575137 | Play__Robot_VO__Word_Fist_Bump | 2 | anim_fistbump_requestoncelong_01 |
| 1093526092 | Play__Robot_Vo__GP_Explorer_Drive_Curious | 21 | anim_explorer_driving01_loop_01 |
| 1101180372 | Play__Robot_VO__Sparked_Workout_Lift_Fail | 3 | anim_workout_lowenergy_getout_02 |
| 1101765759 | Play__Robot_VO__GP_MM_Pattern_Win_Giggle | 12 | anim_codelab_cow_01 |
| 1138165379 | Play__Robot_VO__Sparked_Workout_Break_Lift_Startled | 1 | anim_workout_lowenergy_getout_01 |
| 1143549143 | Play__Robot_VO__Shared_Idea_Short | 32 | anim_fistbump_idle_02 |
| 1145334899 | Play__Robot_Vo__Shared_Surprised_Short | 23 | anim_cozmosays_app_getin |
| 1216170354 | Play__Robot_SFX__Fist_Bump | 1 | anim_fistbump_requestonce_02 |
| 1227825367 | Stop__Robot_VO__Dizzy_Loop_Stop | 1 | anim_dizzy_shake_loop_01 |
| 1233493330 | Play__Robot_Vo__Sparked_Driving_Start | 2 | anim_sparking_driving_start_01 |
| 1250202556 | Play__Robot_VO__QA_Effort_Lift_Heavy | 1 | anim_factory_audio_test_01 |
| 1262728875 | Play__Robot_VO__Codelab_Kitchen_Helium_Idea | 1 | anim_codelab_kitchen_yucky_01 |
| 1279900047 | Play__Robot_Sfx__Srv_Curious | 82 | anim_bored_event_03 |
| 1286585712 | Play__Robot_Sfx__Scrn_Angry_Single | 2 | anim_vc_reaction_nofaceheardyou_01 |
| 1297306135 | Play__Robot_SFX__QA_Scrn_Surprised_Long | 1 | anim_factory_audio_test_01 |
| 1307500180 | Play__Robot_VO__Meet_Cozmo_Thinking | 8 | anim_codelab_staring_loop |
| 1310471692 | Play__Robot_VO__QA_React_Cliff | 1 | anim_factory_audio_test_01 |
| 1322826570 | Play__Robot_Sfx__Srv_Angry | 48 | anim_codelab_ghoulish_creeping_01 |
| 1400293052 | Play__Robot_Vo__Word_Cube_Happy | 3 | anim_reacttoblock_placeblock_01 |
| 1462474442 | Play__Robot_Vo__Onboarding_Eyes_Open | 2 | anim_guarddog_getout_timeout_02 |
| 1467890010 | Play__Robot_Vo__Shared_Effort_Set | 4 | anim_energy_eat_lvl1_09 |
| 1468592374 | Stop__Robot_SFX__Nurture_Feeding_Slurp_3 | 1 | anim_energy_eat_04 |
| 1468592375 | Stop__Robot_SFX__Nurture_Feeding_Slurp_2 | 1 | anim_energy_getin_01 |
| 1480383213 | Play__Robot_VO__Nurture_Repair_Up_Severe | 3 | anim_repair_severe_fix_head_up_01 |
| 1484658355 | Play__Robot_Sfx__Scrn_Happy_Single | 5 | anim_launch_firsttimewakeup_helloplayer |
| 1511466269 | Play__Robot_Vo__React_Stuck_Angry_P1 | 4 | anim_guarddog_interruption_01 |
| 1511466270 | Play__Robot_Vo__React_Stuck_Angry_P2 | 3 | anim_guarddog_interruption_01 |
| 1518322125 | Play__Robot_Vo__Onboarding_Cube_Set_Celebrate | 1 | anim_launch_reacttoputdown |
| 1531806306 | Play__Robot_VO__Fist_Bump_Giggle | 6 | anim_dancing_mambo_01 |
| 1553453500 | Play__Robot_VO__Nurture_Repair_Down_Severe | 3 | anim_repair_severe_fix_head_down_01 |
| 1558032299 | Play__Robot_SFX__Sparked_Workout_Break | 2 | anim_hiccup_playercure_getout |
| 1571365350 | Play__Robot_VO__Nurture_Energy_Effort | 9 | anim_energy_cubeshake_lv2_03 |
| 1580670828 | Play__Robot_VO__Shared_Angry | 1 | anim_pyramid_reacttocube_frustrated_mid_01 |
| 1583427256 | Play__Robot_VO__Nurture_Repair_Jolt_Small | 2 | anim_repair_mild_reaction_02 |
| 1609212516 | Play__Robot_VO__Shared_Interested | 9 | anim_hiking_edgesquintgetin_01 |
| 1612390421 | Play__Robot_VO__GP_Guard_Dog_Interrupt | 2 | anim_guarddog_getout_timeout_02 |
| 1616916842 | Play__Robot_SFX__Scrn_Glitch_Short | 3 | anim_repair_severe_driving_end_01 |
| 1620542011 | Play__Robot_Sfx__Scrn_Sad_Long | 30 | anim_bored_01 |
| 1671409981 | Play__Robot_Vo__GP_Shared_Lose_Growl_Short_01 | 1 | anim_reacttocliff_stuckrightside_02 |
| 1701725212 | Play__Robot_Sfx__Scrn_Curious | 290 | anim_codelab_cow_01 |
| 1701937252 | Play__Robot_VO__Shared_Frustrated_Low | 6 | anim_driving_upset_start_01 |
| 1711545752 | Play__Robot_SFX__Scrn_Glitch_Sad | 5 | anim_repair_severe_driving_loop_01 |
| 1721362201 | Play__Robot_VO__GP_Peekaboo_Peek | 1 | anim_peekaboo_requesttwice_01 |
| 1723715257 | Play__Robot_VO__Nurture_Energy_Sad_Long | 8 | anim_energy_cubenotfound_02 |
| 1733627270 | Play__Robot_VO__Shared_Upgrade_Impressed | 8 | anim_energy_cubedownlvl1_02 |
| 1735580995 | Play__Robot_VO__GP_CS_Thinking_Medium_Got_It | 10 | anim_cozmosays_getin_medium_01 |
| 1764781296 | Play__Robot_VO__React_Stuck_Turtle_Roll_Zen | 3 | anim_energy_eat_lvl1_08 |
| 1770623604 | Play__Robot_VO__GP_Guard_Dog_Snore_Light_Exhale | 4 | anim_guarddog_fakeout_01 |
| 1772137818 | Play__Robot_VO__GP_CS_Cuss_React | 4 | anim_cozmosays_badword_02 |
| 1772402345 | Play__Robot_VO__Nurture_Repair_Fix_Round_Severe_Curious | 1 | anim_repair_severe_fix_roundreaction_01 |
| 1800290694 | Play__Robot_VO__Codelab_Animals_Frog | 1 | anim_codelab_frog_01 |
| 1804693497 | Stop__Robot_Sfx__Mvt_Tread_Backward_Loop_Stop | 3 | anim_freeplay_reacttoface_like_01 |
| 1844409553 | Play__Robot_VO__Sparked_Workout_Lift_Success_Strong | 9 | anim_dancing_mambo_01 |
| 1848688327 | Play__Robot_VO__Codelab_Animals_Duck | 1 | anim_codelab_duck_01 |
| 1851018820 | Play__Robot_VO__Codelab_Kitchen_Helium_Curious | 1 | anim_codelab_kitchen_yucky_01 |
| 1851457028 | Play__Robot_SFX__Nurture_Feeding_Slurp_3 | 8 | anim_energy_eat_01 |
| 1851457029 | Play__Robot_SFX__Nurture_Feeding_Slurp_2 | 7 | anim_energy_eat_01 |
| 1851457030 | Play__Robot_SFX__Nurture_Feeding_Slurp_1 | 7 | anim_energy_eat_01 |
| 1864261839 | Stop__Robot_VO__Shared_Excited_Loop_Stop | 31 | anim_codelab_tasmanian_devil_01 |
| 1888692326 | Play__Robot_Sfx__Mvt_Tread_Backward_Stop | 1 | anim_explorer_drvback_end_01 |
| 1907152766 | Play__Robot_Sfx__Srv_Surprised | 129 | anim_bored_event_02 |
| 1923508322 | Play__Robot_Sfx__Scrn_Surprised_Long | 15 | anim_bored_event_03 |
| 1939604322 | Play__Robot_Vo__GP_Explorer_Backup_Beep | 5 | anim_explorer_drvback_loop_01 |
| 1950409291 | Play__Robot_VO__Nurture_Energy_Wakeup | 1 | anim_energy_wakeup_01 |
| 1957283066 | Play__Robot_Vo__React_Wheely_Spin | 2 | anim_memorymatch_successhand_cozmo_04 |
| 1961931745 | Play__Robot_Sfx__Scrn_Happy_Long | 32 | anim_codelab_duck_01 |
| 1992185148 | Play__Robot_Vo__GP_Keepaway_Fakeout_Pounce_Fast | 3 | anim_keepaway_fakeout_03 |
| 2001087969 | Play__Robot_VO__Sing_Getin_02_1 | 1 | anim_cozmosings_getin_02 |
| 2001087970 | Play__Robot_VO__Sing_Getin_02_2 | 1 | anim_cozmosings_getin_02 |
| 2007174956 | Play__Robot_VO__Singing_Getin_1 | 1 | anim_cozmosings_getin_01 |
| 2007174958 | Play__Robot_VO__Singing_Getin_3 | 1 | anim_cozmosings_getin_01 |
| 2007174959 | Play__Robot_VO__Singing_Getin_2 | 1 | anim_cozmosings_getin_01 |
| 2046364900 | Play__Robot_Vo__GP_Shared_Lose_Growl_Medium | 4 | anim_hiccup_withreaction_01 |
| 2054953516 | Play__Robot_Vo__Shared_Surprised | 35 | anim_codelab_cow_01 |
| 2057205297 | Play__Robot_VO__Shared_Squint | 9 | anim_codelab_getin_01 |
| 2081938528 | Play__Robot_VO__Shared_Upgrade_Curious | 8 | anim_codelab_magicfortuneteller_inquistive |
| 2098273712 | Play__Robot_Vo__Word_Keepaway_Sad | 2 | anim_rtpkeepaway_playerno_01 |
| 2128944011 | Play__Robot_Sfx__Srv_Happy | 107 | anim_codelab_lion_01 |
| 2130053793 | Play__Robot_Vo__Shared_Snore_Short | 4 | anim_gotosleep_getout_01 |
| 2134240601 | Play__Robot_VO__Dizzy_Shake_Stop | 5 | anim_dizzy_reaction_medium_01 |
| 2147481440 | Play__Robot_Vo__Shared_Sad_Long | 4 | anim_fistbump_fail_01 |
| 2147550587 | Play__Robot_VO__Word_Play_Level_1_Request | 2 | anim_play_requestplay_level1_01 |
| 2151470956 | Play__Robot_VO__GP_CS_Getout_Confused_P1 | 4 | anim_cozmosays_getout_long_01 |
| 2151470959 | Play__Robot_VO__GP_CS_Getout_Confused_P2 | 1 | anim_laser_drive_03 |
| 2159643843 | Play__Robot_Vo__Shared_Celebrate_Spin | 3 | anim_memorymatch_failgame_player_02 |
| 2180021393 | Play__Robot_Sfx__Mvt_Tread_Backward_Loop_Play | 3 | anim_freeplay_reacttoface_like_01 |
| 2183808353 | Play__Robot_VO__GP_Guard_Dog_Fakeout_1 | 1 | anim_guarddog_fakeout_01 |
| 2183808354 | Play__Robot_VO__GP_Guard_Dog_Fakeout_2 | 1 | anim_guarddog_fakeout_02 |
| 2183808355 | Play__Robot_VO__GP_Guard_Dog_Fakeout_3 | 1 | anim_guarddog_fakeout_03 |
| 2184979880 | Play__Robot_Vo__GP_Shared_Win_ChaChaCha | 2 | anim_speedtap_wingame_intensity02_01 |
| 2188209935 | Play__Robot_VO__Shared_Hiccup_Relief | 7 | anim_energy_eat_01 |
| 2208086756 | Play__Robot_VO__GP_MM_Pattern_Win_Laugh_Short | 3 | anim_memorymatch_failgame_player_01 |
| 2216609612 | Play__Robot_VO__Sparked_Workout_Lift_Success_Weak | 3 | anim_workout_highenergy_trans_01 |
| 2222654907 | Play__Robot_Vo__GP_QT_Tap_Effort | 13 | anim_codelab_cubetap |
| 2241122639 | Play__Robot_VO__Nurture_Energy_Sad_Short | 15 | anim_energy_cubedownlvl2_02 |
| 2247677502 | Play__Robot_VO__Sparked_Workout_Lift_Success_Showoff | 1 | anim_workout_highenergy_getout_01 |
| 2259447157 | Play__Robot_Vo__Onboarding_Cube_Lifted_React_Woohoo | 1 | anim_launch_reacttocubepickup |
| 2276804470 | Play__Robot_VO__Nurture_Energy_Tired | 11 | anim_energy_cubedown_02 |
| 2283733205 | Stop__Robot_SFX__Sparked_Workout_Break_Loop_Stop | 2 | anim_dizzy_reaction_medium_02 |
| 2294544082 | Play__Robot_Vo__GP_Explorer_Drive_Stop | 10 | anim_cozmosays_app_getout_01 |
| 2327316800 | Play__Robot_Vo__GP_Explorer_Shake_Out | 2 | anim_explorer_getout_01 |
| 2332165935 | Play__Robot_SFX__Scrn_Angry_Loop_Play | 1 | anim_pyramid_reacttocube_frustrated_high_01 |
| 2347235575 | Play__Robot_Sfx__Scrn_Curious_Single | 18 | anim_energy_idlel1_03 |
| 2348859489 | Play__Robot_VO__Codelab_Halloween_Ghoul | 1 | anim_codelab_ghoulish_creeping_01 |
| 2350479588 | Play__Robot_VO__Codelab_Animals_Rooster | 4 | anim_codelab_rooster_01 |
| 2361443718 | Play__Robot_VO__Pet_Detection_Growl | 4 | anim_petdetection_dog_03 |
| 2366089672 | Play__Robot_VO__Nurture_Repair_Complete | 1 | anim_repair_reaction_01 |
| 2370771958 | Play__Robot_Sfx__Scrn_Sad | 50 | anim_codelab_frightenedcozmo_01 |
| 2383960197 | Play__Robot_VO__Codelab_Animals_Sheep_1 | 1 | anim_codelab_sheep_01 |
| 2383960198 | Play__Robot_VO__Codelab_Animals_Sheep_2 | 1 | anim_codelab_sheep_01 |
| 2413162080 | Play__Robot_Vo__GP_Shared_Lose_Look_Up_Surprised | 1 | anim_speedtap_losegame_intensity03_01 |
| 2419377129 | Play__Robot_VO__GP_Guard_Dog_Yawn | 1 | anim_guarddog_getout_timeout_01 |
| 2435936364 | Play__Robot_Sfx__Srv_Happy_Long | 61 | anim_codelab_cow_01 |
| 2445593112 | Play__Robot_VO__Codelab_Halloween_Frightened | 1 | anim_codelab_frightenedcozmo_01 |
| 2452343422 | Play__Robot_Vo__Sparked_Out | 1 | anim_hiccup_selfcure_getout |
| 2454903272 | Play__Robot_SFX__Sparked_Workout_Break_Loop | 2 | anim_dizzy_reaction_medium_02 |
| 2457314414 | Play__Robot_Vo__Shared_Snobby | 2 | anim_peekaboo_failgetout_01 |
| 2492717357 | Play__Robot_VO__Shared_Inhale_Breath_Medium | 8 | anim_codelab_getin_01 |
| 2493765627 | Play__Robot_SFX__Nurture_Feeding_Slurp_Severe_End | 1 | anim_energy_eat_03 |
| 2504617368 | Play__Robot_VO__Codelab_Halloween_Zombie_1 | 1 | anim_codelab_zombiecrawl_01 |
| 2504617371 | Play__Robot_VO__Codelab_Halloween_Zombie_2 | 1 | anim_codelab_zombiecrawl_01 |
| 2553575382 | Play__Robot_VO__GP_Guard_Dog_Snore_Light_Inhale | 4 | anim_guarddog_fakeout_01 |
| 2564162256 | Play__Robot_VO__Dizzy_React_Soft | 1 | anim_dizzy_reaction_soft_03 |
| 2569312132 | Play__Robot_VO__Codelab_Countdown_2 | 1 | anim_codelab_123go |
| 2569312133 | Play__Robot_VO__Codelab_Countdown_3 | 1 | anim_codelab_123go |
| 2569312135 | Play__Robot_VO__Codelab_Countdown_1 | 1 | anim_codelab_123go |
| 2584633397 | Play__Robot_Sfx__Scrn_Sad_Short | 28 | anim_dizzy_reaction_hard_01 |
| 2589648919 | Play__Robot_Vo__Shared_Bored_Look_Up | 3 | anim_bored_event_01 |
| 2589771301 | Play__Robot_VO__GP_Guard_Dog_Snore_Medium_Inhale | 3 | anim_guarddog_getout_timeout_01 |
| 2606311637 | Play__Robot_Vo__GP_Keepaway_Fakeout_Sneaky_Start | 2 | anim_keepaway_fakeout_06 |
| 2613090854 | Play__Robot_Sfx__Mvt_Tread_Backward_Start | 2 | anim_explorer_drvback_start_01 |
| 2633747393 | Play__Robot_SFX__Cube_Energy_Transfer | 1 | anim_feeding_test_01 |
| 2638083869 | Play__Robot_Vo__React_Pickup | 1 | anim_reacttocliff_turtleroll_04 |
| 2652548234 | Play__Robot_Sfx__Mvt_Tread_Forward_Start | 35 | anim_driving_upset_start_01 |
| 2666670780 | Play__Robot_Sfx__Scrn_Blink | 261 | anim_bored_event_01 |
| 2670470879 | Play__Robot_Vo__Sparked_Driving_Look | 7 | anim_pounce_drive_01 |
| 2679819871 | Play__Robot_VO__Shared_Excited_Loop_Play | 31 | anim_codelab_tasmanian_devil_01 |
| 2681596674 | Play__Robot_SFX__Scrn_Happy_Loop_Play | 2 | anim_meetcozmo_reenrollment_sayname_02 |
| 2687916921 | Play__Robot_VO__Word_Peekaboo_Level_1 | 2 | anim_peekaboo_requestonce_01 |
| 2691636253 | Play__Robot_VO__GP_Peekaboo_Success | 1 | anim_peekaboo_successgetout_01 |
| 2693760973 | Play__Robot_VO__Sparked_Succeed_Tada | 2 | anim_pyramid_success_01 |
| 2694671152 | Play__Robot_Vo__Onboarding_Cube_Set_First | 2 | anim_launch_lifteffortplacehigh_01 |
| 2694835404 | Play__Robot_VO__Word_Memory_Match_Happy | 2 | anim_rtpmemorymatch_yes_01 |
| 2721235403 | Play__Robot_VO__Shared_Curious_Mutter | 16 | anim_guarddog_settle_01 |
| 2741090610 | Play__Robot_Vo__Shared_Bored_Sigh_Short | 11 | anim_bored_01 |
| 2743085071 | Play__Robot_Vo__GP_Keepaway_Get_In_Ready | 5 | anim_keepaway_getin_03 |
| 2763212437 | Play__Robot_Vo__GP_Shared_Win_Laugh | 5 | anim_reacttoblock_audioblockcrash |
| 2784611827 | Play__Robot_Vo__Onboarding_Curious_Look_Up | 1 | anim_launch_firsttimewakeup |
| 2797106178 | Play__Robot_VO__Nurture_Play_Getout | 1 | anim_play_getout_01 |
| 2818178987 | Play__Robot_SFX__Scan_Stop_Bell | 4 | anim_meetcozmo_lookface_getout |
| 2820253451 | Stop__Robot_VO__GP_Guard_Dog_Fail_Loop | 2 | anim_guarddog_getout_busted_01 |
| 2827992012 | Play__Robot_SFX__Repair_Calibrate | 2 | anim_repair_fix_getready_01 |
| 2843691623 | Play__Robot_VO__Nurture_Energy_Severe_Stop | 2 | anim_energy_react_stop_01 |
| 2861844754 | Play__Robot_Vo__Sparked_Fail | 1 | anim_sparking_fail_01 |
| 2884456673 | Play__Robot_Vo__Shared_Excited | 9 | anim_freeplay_reacttoface_identified_03 |
| 2885068477 | Play__Robot_VO__Sparked_Workout_Lift_Fail_Struggle_Longest | 3 | anim_workout_lowenergy_getout_02 |
| 2927747014 | Play__Robot_SFX__QA_Scrn_Sad_Long | 3 | anim_energy_idlel2_01 |
| 2929211683 | Play__Robot_Sfx__Scrn_Curious_Short | 112 | anim_codelab_123go |
| 2970584318 | Play__Robot_VO__Nurture_Energy_Cube_Charged | 3 | anim_codelab_tinyorchestra_takataka_01 |
| 2974471057 | Play__Robot_Sfx__Scrn_Angry | 61 | anim_codelab_scarycozmo_01 |
| 2978943571 | Play__Robot_VO__Codelab_Animals_Rattle_Snake | 1 | anim_codelab_rattle_snake_01 |
| 2993967144 | Play__Robot_Vo__Shared_Idea | 35 | anim_codelab_tiger_01 |
| 2997626993 | Play__Robot_Vo__Shared_Hiccup | 5 | anim_hiccup_01 |
| 2997826876 | Play__Robot_SFX__Nurture_Feeding_Severe_Slurp_2 | 2 | anim_energy_eat_03 |
| 2997826879 | Play__Robot_SFX__Nurture_Feeding_Severe_Slurp_1 | 4 | anim_energy_eat_03 |
| 3016311342 | Play__Robot_VO__QA_GP_Peekaboo_Thrice_3 | 1 | anim_factory_audio_test_01 |
| 3018392957 | Play__Robot_VO__GP_CS_Cuss_Nope | 5 | anim_cozmosays_badword_01 |
| 3020031119 | Play__Robot_Vo__Onboarding_Curious_Look_Around | 1 | anim_launch_firsttimewakeup |
| 3025145855 | Play__Robot_Vo__Shared_Happy_Loop_Play | 3 | anim_fistbump_success_02 |
| 3031263429 | Play__Robot_Sfx__Scrn_Curious_Long | 34 | anim_bored_event_01 |
| 3056349377 | Play__Robot_VO__Pet_Detection_Bark | 4 | anim_petdetection_dog_03 |
| 3062870207 | Play__Robot_VO__QA_Shared_Angry | 1 | anim_factory_audio_test_01 |
| 3078732004 | Play__Robot_VO__Nurture_Repair_Severe_Start | 2 | anim_repair_severe_getin_01 |
| 3080967596 | Play__Robot_VO__Dizzy_Hard_2 | 1 | anim_dizzy_reaction_hard_01 |
| 3080967599 | Play__Robot_VO__Dizzy_Hard_1 | 1 | anim_dizzy_reaction_hard_01 |
| 3089977461 | Play__Robot_VO__Shared_Pain | 1 | anim_workout_lowenergy_getout_01 |
| 3097808214 | Play__Robot_Vo__Word_Keepaway_Excited | 2 | anim_rtpkeepaway_playeryes_01 |
| 3111285294 | Stop__Robot_VO__Shared_Angry_Muttering_Loop_Stop | 9 | anim_dizzy_reaction_medium_03 |
| 3113369638 | Play__Robot_VO__Hiking_Hum_Happy_Short | 3 | anim_hiking_driving_loop_01 |
| 3183384229 | Play__Robot_VO__GP_CS_Thinking_Long | 9 | anim_codelab_cow_01 |
| 3200991712 | Play__Robot_Vo__Shared_Effort_Short | 5 | anim_reacttocliff_stuckrightside_01 |
| 3202816225 | Play__Robot_Vo__React_Cliff | 1 | anim_reacttocliff_edgeliftup_01 |
| 3205213409 | Play__Robot_Vo__External_Cozmo_Processing | 31 | anim_codelab_tasmanian_devil_01 |
| 3207916529 | Play__Robot_Vo__GP_Shared_Lose_Growl_Short | 17 | anim_dizzy_pickup_01 |
| 3218891970 | Play__Robot_Vo__GP_Shared_Lose_Fit_Medium | 2 | anim_memorymatch_failgame_cozmo_01 |
| 3220792573 | Play__Robot_SFX__Scan_Single | 1 | anim_meetcozmo_lookface_02 |
| 3286982676 | Play__Robot_VO__GP_MM_Pattern_Struggle_Shocked | 1 | anim_memorymatch_reacttopattern_struggle_03 |
| 3293965457 | Play__Robot_SFX__Scrn_Glitch_Sad_Long | 1 | anim_repair_severe_wakeup_01 |
| 3296388559 | Play__Robot_VO__Word_Fist_Bump_Request | 2 | anim_fistbump_requestonce_01 |
| 3296787010 | Play__Robot_VO__Sparked_Workout_Lift_Success_Throw_Block | 2 | anim_reacttocliff_turtleroll_05 |
| 3308460754 | Play__Robot_SFX__Effort_Fail | 2 | anim_energy_eat_lvl1_07 |
| 3312564867 | Play__Robot_VO__Sparked_Workout_Lift_Fail_Tired | 6 | anim_cozmosays_getout_medium_01 |
| 3318593152 | Play__Robot_VO__GP_Peekaboo_Fail | 1 | anim_peekaboo_fail_01 |
| 3320332885 | Play__Robot_Vo__Onboarding_Cube_Lifted_React_Taka | 2 | anim_guarddog_getout_untouched_02 |
| 3398455981 | Play__Robot_Vo__Shared_Effort_Lift_Heavy | 1 | anim_energy_eat_04 |
| 3400453885 | Play__Robot_Vo__Shared_Fussy | 6 | anim_keepaway_losegame_03 |
| 3415600454 | Play__Robot_SFX__Scrn_Glitch_Long | 3 | anim_repair_mild_fix_fail_01 |
| 3446648261 | Play__Robot_Vo__React_Stuck_Turtle_Roll_Fail_P1 | 3 | anim_reacttocliff_turtleroll_05 |
| 3446648262 | Play__Robot_Vo__React_Stuck_Turtle_Roll_Fail_P2 | 2 | anim_reacttocliff_turtlerollfail_01 |
| 3446648263 | Play__Robot_Vo__React_Stuck_Turtle_Roll_Fail_P3 | 2 | anim_reacttocliff_stuckrightside_03 |
| 3451388870 | Play__Robot_VO__Shared_Frantic_Muttering_Loop_Play | 2 | anim_guarddog_getout_playersucess_01 |
| 3456819050 | Play__Robot_VO__Shared_Thinking_Short | 9 | anim_energy_eat_01 |
| 3460255911 | Play__Robot_Vo__Word_Keepaway_Request | 5 | anim_rtpkeepaway_askforgame_01 |
| 3461416271 | Play__Robot_VO__Nurture_Repair_Complete_Curious | 1 | anim_repair_reaction_01 |
| 3465206791 | Stop__Robot_SFX__Bpk_Blue_Loop_Stop | 1 | anim_launch_firsttimewakeup |
| 3470930658 | Play__Robot_Sfx__Mvt_Tread_Forward_Stop | 16 | anim_driving_upset_end_01 |
| 3491658847 | Play__Robot_Sfx__Srv_Angry_Long | 32 | anim_bored_event_04 |
| 3501460118 | Play__Robot_Sfx__Scrn_Angry_Long | 13 | anim_cozmosings_getin_02 |
| 3515365849 | Play__Robot_VO__Pyramid_Giggle | 2 | anim_pyramid_reacttocube_happy_high_01 |
| 3519620195 | Play__Robot_VO__Cozmo_Singing_80bpm | 1 | anim_cozmosings_80_song_01 |
| 3522657877 | Play__Robot_SFX__Srv_Curious_Loop_Play | 1 | anim_reacttocliff_turtleroll_05 |
| 3524061431 | Play__Robot_Vo__Shared_Fall_Asleep | 3 | anim_gotosleep_getin_01 |
| 3531557633 | Play__Robot_Vo__Shared_Happy | 67 | anim_codelab_chicken_01 |
| 3537517197 | Play__Robot_Vo__React_3_Cube_Topple_P1 | 3 | anim_keepaway_wingame_02 |
| 3537517198 | Play__Robot_Vo__React_3_Cube_Topple_P2 | 3 | anim_keepaway_wingame_02 |
| 3545035822 | Play__Robot_VO__Nurture_Repair_Jolt_Medium | 3 | anim_repair_severe_reaction_01 |
| 3556451871 | Play__Robot_VO__Nurture_Energy_Tired_Loop | 4 | anim_energy_driveloop_01 |
| 3556785413 | Play__Robot_Vo__Shared_Curious | 21 | anim_codelab_lion_01 |
| 3559153577 | Play__Robot_Sfx__Scrn_Curious_Pitch_Up | 46 | anim_cozmosays_getin_medium_01 |
| 3560671663 | Play__Robot_Vo__Onboarding_Cube_Set_Wow | 1 | anim_launch_reacttoputdown |
| 3560778311 | Play__Robot_Sfx__Scrn_Look | 198 | anim_bored_getout_02 |
| 3564343056 | Play__Robot_SFX__Wink | 1 | anim_memorymatch_successhand_player_02 |
| 3588842637 | Stop__Robot_VO__Nurture_Energy_Tired_Loop | 4 | anim_energy_driveloop_01 |
| 3606017555 | Play__Robot_Sfx__Srv_Surprised_Long | 25 | anim_codelab_frightenedcozmo_01 |
| 3606845375 | Play__Robot_Vo__Sparked_Driving | 3 | anim_sparking_driving_loop_02 |
| 3613386685 | Play__Robot_Sfx__Srv_Sad | 18 | anim_energy_cubeshake_lv2_03 |
| 3630074233 | Play__Robot_VO__Word_Energy_Shake_Cube | 2 | anim_energy_cubeshake_01 |
| 3651300059 | Play__Robot_VO__GP_MM_Pattern_Taunt_Derr | 1 | anim_memorymatch_failhand_player_03 |
| 3651618653 | Play__Robot_Vo__Onboarding_See_Cube_First | 1 | anim_launch_reacttocube |
| 3660085349 | Play__Robot_Vo__Word_Cube_Request | 5 | anim_reacttoblock_ask_01 |
| 3678808343 | Play__Robot_Sfx__Scrn_Happy_Short | 70 | anim_codelab_rooster_01 |
| 3692253876 | Play__Robot_VO__GP_Peekaboo_Thrice_2 | 1 | anim_peekaboo_requestthrice_01 |
| 3692253877 | Play__Robot_VO__GP_Peekaboo_Thrice_3 | 1 | anim_peekaboo_requestthrice_01 |
| 3692253879 | Play__Robot_VO__GP_Peekaboo_Thrice_1 | 1 | anim_peekaboo_requestthrice_01 |
| 3698170420 | Play__Robot_Vo__React_Face_Suspicious | 1 | anim_hiking_observe_01 |
| 3699079406 | Play__Robot_Sfx__Srv_Sad_Short | 2 | anim_energy_idlel2_search_02 |
| 3700907145 | Play__Robot_VO__GP_MM_Pattern_Struggle_Um | 1 | anim_memorymatch_reacttopattern_struggle_02 |
| 3704466058 | Stop__Robot_VO__Cozmo_Singing_Stop | 3 | anim_cozmosings_100_song_01 |
| 3727241044 | Play__Robot_Vo__Shared_Effort_Pounce | 14 | anim_energy_eat_lvl1_08 |
| 3728668920 | Play__Robot_VO__Nurture_Repiar_Fix_Round_Severe_Hopeful | 1 | anim_repair_severe_fix_roundreaction_01 |
| 3743522050 | Play__Robot_VO__Shared_Angry_Muttering_Loop_Play | 9 | anim_dizzy_reaction_medium_03 |
| 3765708529 | Play__Robot_Sfx__Srv_Angry_Short | 11 | anim_bored_event_04 |
| 3774252557 | Play__Robot_Sfx__Scrn_Surprised | 64 | anim_bored_getout_01 |
| 3786892977 | Play__Robot_VO__GP_Guard_Dog_Fail_Loop | 2 | anim_guarddog_getout_busted_01 |
| 3805821586 | Play__Robot_VO__Cozmo_Singing_120bpm | 1 | anim_cozmosings_120_song_01 |
| 3810035423 | Play__Robot_Vo__GP_Shared_Win_Medium | 6 | anim_memorymatch_failgame_player_03 |
| 3822640315 | Play__Robot_Vo__Sparked_Surprise | 3 | anim_codelab_getout_01 |
| 3824979789 | Play__Robot_Vo__Shared_Effort_Lift | 12 | anim_codelab_lightshow_idle |
| 3829315205 | Play__Robot_VO__Codelab_Animals_Cow_1 | 4 | anim_codelab_cow_01 |
| 3829315206 | Play__Robot_VO__Codelab_Animals_Cow_2 | 4 | anim_codelab_cow_01 |
| 3852140140 | Play__Robot_VO__Codelab_Countdown_Go | 1 | anim_codelab_123go |
| 3855902783 | Play__Robot_VO__Codelab_Firetruck | 4 | anim_petdetection_dog_02 |
| 3867399020 | Play__Robot_VO__QA_React_Stuck_Turtle_Roll_Fail_3 | 1 | anim_factory_audio_test_01 |
| 3878465287 | Play__Robot_SFX__Scrn_Glitch_Sad_Short | 1 | anim_repair_severe_driving_loop_03 |
| 3890885607 | Play__Robot_VO__Word_Play_Level_1_Shout | 2 | anim_play_requestplay_level1_01 |
| 3894707430 | Stop__Robot_SFX__Scrn_Happy_Loop_stop | 3 | anim_meetcozmo_reenrollment_sayname_01 |
| 3905586496 | Play__Robot_SFX__Bored_Slot | 1 | anim_bored_event_04 |
| 3928693597 | Play__Robot_Vo__Shared_Giggle_Short | 12 | anim_codelab_tiger_01 |
| 3952553918 | Play__Robot_Sfx__Scrn_Surprised_Short | 16 | anim_dizzy_pickup_03 |
| 3957181661 | Play__Robot_VO__Shared_Interested_Long | 5 | anim_codelab_lightshow_idle |
| 3962217785 | Play__Robot_VO__Word_Energy_Request_Level_1 | 2 | anim_energy_requestlvlone_01 |
| 3962217786 | Play__Robot_VO__Word_Energy_Request_Level_2 | 6 | anim_energy_cubedownlvl2_02 |
| 3969150064 | Play__Robot_Sfx__Srv_Curious_Long | 27 | anim_codelab_cow_01 |
| 4013569785 | Play__Robot_SFX__Bored_Brickout | 1 | anim_bored_event_03 |
| 4040383078 | Play__Robot_VO__Meet_Cozmo_Got_It | 10 | anim_energy_cubedownlvl1_03 |
| 4043328071 | Play__Robot_VO__QA_React_Wheely_Spin | 1 | anim_factory_audio_test_01 |
| 4047754278 | Play__Robot_Vo__Shared_Curious_Short | 39 | anim_codelab_getin_01 |
| 4054065165 | Play__Robot_Sfx__Srv_Surprised_Short | 22 | anim_codelab_vampirebite_01 |
| 4061224253 | Play__Robot_VO__GP_Keepaway_Win_Dance | 2 | anim_keepaway_wingame_01 |
| 4090420021 | Play__Robot_VO__Word_Memory_Match_Request | 3 | anim_rtpmemorymatch_request_01 |
| 4112591521 | Play__Robot_VO__Pet_Detection_Roar_End | 8 | anim_codelab_tiger_01 |
| 4173776344 | Play__Robot_Vo__Word_Peekaboo_Request | 4 | anim_peekaboo_getin_01 |
| 4176723711 | Play__Robot_VO__Pet_Detection_Roar | 8 | anim_codelab_tiger_01 |
| 4199618846 | Play__Robot_Vo__Shared_Awe | 14 | anim_energy_cubeshakelvl1_03 |
| 4217319781 | Play__Robot_VO__Nurture_Play_Concern_Short | 2 | anim_play_idle_01 |
| 4222762077 | Play__Robot_VO__Nurture_Repair_Down | 3 | anim_repair_fix_head_down_01 |
| 4228327806 | Play__Robot_Vo__Shared_Pounce_Fail | 2 | anim_pounce_fail_01 |
| 4256207922 | Play__Robot_VO__Codelab_Halloween_Wolfman | 1 | anim_codelab_scarycozmo_01 |
| 4268262662 | Play__Robot_Vo__Sparked_Ready_To_Go | 8 | anim_energy_eat_01 |
| 4286366971 | Stop__Robot_Vo__Shared_Happy_Loop_Stop | 3 | anim_fistbump_success_02 |

## Workshop implementation in 0.3.27

Put-down dispatch uses the observed face/cube combination. Ordinary choices retain an activity preference across decisions using the Socialize, PlayAlone, Hiking and Singing strategy durations. The continuity bonus is Workshop tuning. Sensor and control interruptions retain priority. Singing starts on cooldown and uses the stock play-need graph and a Workshop uniform draw for the randomness window. Freeplay can initiate Guard Dog and Peekaboo without spending Sparks. Workshop uses its existing activity prerequisites and progression, so unlock behavior differs from the original.

Hiking periodically steers toward less-visited space while moving, uses differential wheel speeds for curves and makes head glances after measured travel. Its steering gains, glance angles and timing are Workshop tuning. Map queries, physical cliff signals and stale-telemetry cancellation stay active. The original separately configures drive start, loop and end triggers. Its six driving loop variants carry distinct eye/head timelines and audio events.

Remaining differences include exact native chooser arbitration, all objective-based fist-bump probabilities, beacon delivery, complete unlock gates, every recorded voice variant and identical motion choreography. Configuration and successful compilation do not establish physical acceptance.

Open-ground travel in 0.3.29 requests 200 mm/s. A sad Freeplay departure uses a lowered head, a sigh and 150 mm/s for up to 2.4 seconds. These speeds and the sad walk are Workshop design choices.
