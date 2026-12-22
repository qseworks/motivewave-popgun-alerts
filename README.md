# Popgun Alerts for MotiveWave

Popgun Alerts marks a completed inside–outside pattern and draws the outside bar’s range. The setup stays neutral until the **first later close** above the high or below the low. This standalone price overlay never places orders.

**[Download PopgunAlerts.jar](https://github.com/qseworks/motivewave-popgun-alerts/releases/download/v1.0.0/PopgunAlerts.jar)** · [v1.0.0 release notes](https://github.com/qseworks/motivewave-popgun-alerts/releases/tag/v1.0.0) · [Installation](#install-and-alerts)

![Two neutral gold setups with a later teal confirmation above 108 and a later red confirmation below 98](docs/popgun-example.png)

*The study drew the ranges and markers on [invented one-minute bars](test/POPGUN_SYNTHETIC.csv). At 09:33 the candle trades beyond both edges but closes inside. The next candle closes exactly at 108. Only the 09:35 close at 109 confirms the break.*

[Settings](#settings) · [Pattern rules](#pattern-rules) · [Replay](#check-it-in-replay) · [Build and tests](#build-and-tests)

## Install and alerts

Tested on **MotiveWave 7.1.7 for macOS**. Get the [ready-to-import JAR](https://github.com/qseworks/motivewave-popgun-alerts/releases/download/v1.0.0/PopgunAlerts.jar) from [release v1.0.0](https://github.com/qseworks/motivewave-popgun-alerts/releases/tag/v1.0.0) or [build it locally](#build-and-tests). The JAR is the only file you need to install. For **Study → qseworks → Popgun Alerts**, use the local build. The published v1.0.0 JAR uses the original menu.

1. In a price chart open **Study → All Studies**. On the tested Mac, **⌘T** opens the same dialog.
2. Select **Import → Add**, choose `PopgunAlerts.jar` and click **Import**. Search for **Popgun Alerts**. Both **Overlay** and **Signal** should be checked.
3. Select it and click **OK**. Leave **Expire after bars** at zero and the manual range off for the standard pattern.
4. To receive popups, open **Signals**, keep **All** checked, check **Enabled** and set **Show Alert Popup** to **Yes**. For only one direction, clear **All**, choose the signal and enable it. Review the sound and email choices before continuing.
5. Click **Add**. Without enabled alerts, the drawings still appear. Adding the study or changing its settings reconstructs historical markers silently.

| Chart mark | Meaning |
| --- | --- |
| Gold diamond above the outside bar | Setup complete. The two gold lines show its high and low. |
| Teal ▲ below a later candle | **Popgun close above range**. The candle closed strictly above the upper edge. |
| Red ▼ above a later candle | **Popgun close below range**. The candle closed strictly below the lower edge. |

The lines stop at confirmation or expiry. For a pending setup they extend through the last completed candle. Zoom in if adjacent markers overlap at a compressed bar width.

## Settings

| Control | Default | Effect |
| --- | --- | --- |
| Expire after bars | 0 | Wait indefinitely within loaded history. A value of 3 permits any of the next three completed bars, including the third. |
| Require overlap with manual range | Off | Accept the setup only when the outside bar touches or intersects the interval between Price A and Price B. |
| Price A and Price B | 0, 0 | Enter the edges in either order. Matching prices select one level. For a wider proximity filter, widen the interval. |
| Chart | Gold, teal, red and light fill | Change the three colors or turn off shading. The two boundary lines remain. |

**Using a plotted Zone.** Copy its bounds into Price A and Price B by hand and enable the filter. This is one static interval applied to all loaded setups. The overlay does not access The Zone, follow its changes or reconstruct historical zones. Recheck the prices after a symbol change. When replaying, choose bounds you could have known at that point.

## Pattern rules

1. Bar 1 supplies the reference high and low.
2. Bar 2 is strictly inside bar 1. Its high is lower and its low is higher.
3. Bar 3 is strictly outside **bar 2**. Its high is higher and its low is lower. It may still fit inside bar 1. Only a completed bar 3 gets a diamond.
4. Starting with bar 4, wait for a completed close above bar 3’s high or below its low. A wick, an exact touch or an unfinished candle never triggers. The first qualifying close resolves that setup permanently for that pass.

### Source and variant

Jeffrey Kennedy’s *The Best of Trader’s Classroom*, “Popguns,” printed pp. 25–27, names the two pattern bars. The follow-up *The Popgun* lesson counts the prior reference as well. *Trading a Popgun in the US Dollar Index* (May 13, 2013), *The Popgun* (May 30, 2018) and the spoken *Look for the Pop!* lesson (2019) support a later close beyond **bar 3**. The Whirlpool example allows intervening candles. The strict high-to-high and low-to-low comparisons follow the spoken explanation and corroborating notes.

*My Favorite Bar Patterns – Part 2* (September 1, 2021) teaches a different trigger using **bar 1**. Its gold example can qualify on bar 3 itself. This version uses only the earlier bar-3 rule. For example, with successive high/low pairs of 110/90, 105/95 and 108/93, a later close at 109 confirms upward even though it is below 110.

### Implementation choices

- Each setup stays independent. A new one can form on a candle that confirms an older one. Multiple ranges resolved in the same direction on the same close produce one triangle and one signal with a count.
- Expiry, the manual interval, combined notifications and display choices are software options. The study adds no wave count, prediction, entry, stop or order logic.
- Use chronological time bars with distinct end times. The study uses the SDK’s high, low and close values directly. A malformed completed candle ends pending ranges and restarts detection. A forming last candle contributes no prices.
- Recalculation uses only the available completed history and, during replay, bars whose end time has arrived. Scrolling does not redefine the calculation window. Revised prices or additional loaded history can change past results.
- Only a fresh bar-close callback can submit a signal. Historical loads, initial attachment, settings changes and repeated callbacks do not send a backlog. Rewinding rebuilds the chart. MotiveWave controls whether it displays another alert for a previously signaled timestamp.

## Check it in replay

Use a separate unsaved time chart. Open **View → Replay Mode**. In replay settings, set **Replay Link** to **Window**. Choose a start time before a visible confirmation. Use **Forward** to advance one bar at a time. The setup should remain neutral until the first qualifying candle closes. Rewind to see the later marker disappear. Leave trading controls untouched.

For a deterministic check, the [CSV](test/POPGUN_SYNTHETIC.csv) is read directly by the SDK test. Times identify **bar starts in UTC**. No market-data import is required.

| Candle | Expected after close |
| --- | --- |
| 09:32 | Gold diamond and 93–108 range |
| 09:33 and 09:34 | Wicks through the range, then a close exactly at 108. No signal. |
| 09:35 | One upward signal at 109 |
| 09:38 | New gold diamond and 98–114 range |
| 09:39 and 09:40 | No signal on a wick or the close exactly at 98 |
| 09:41 and 09:42 | One downward signal at 97, then no repeat at 96 |

Set expiry to 2 and both ranges expire before confirmation. Set it back to 0 and use a manual range of 113–114 to retain only the second setup.

## Build and tests

Use a JDK that supports `--release 25` and the matching MotiveWave SDK. The default SDK path is `/Applications/MotiveWave.app/Contents/Java/mwave_sdk.jar`. Set `JAVA_HOME` or `MW_SDK` for a custom installation. For the macOS integration check, `MW_CONTENTS` should point at the matching app’s `Contents` directory.

```sh
./build.sh
./test-sdk.sh
```

The first command validates the archive and runs the detector tests before writing `dist/PopgunAlerts.jar`. The second uses the installed desktop libraries, a temporary home and macOS `sandbox-exec` with networking disabled. It renders `dist/PopgunAlerts-preview.png` from the packaged drawing classes. Neither script installs the study.

| Verification | Observed result |
| --- | --- |
| [Detector](test/popgun/PopgunTest.java) | 41,165 checks passed. An independent scan agreed after each of 3,000 history prefixes. Cases include ties, both directions, intervening wicks, overlaps, expiry, invalid prices and the manual filter. |
| [SDK](test/popgun/StudyTest.java) | 79 checks passed, including the `qseworks` menu. The test loads the JAR’s public study class and descriptors. It uses SDK SettingsBase with simulated series, clock, signal and drawing contexts. It rejects reads of future or forming prices and checks actual marker pixels. |
| Desktop before the menu change | Imported via All Studies. Both directions appeared in history, with no historical popups. On a separate untitled daily chart, window-only replay produced one upside popup at the confirming close. Two further tick steps produced no repeat. Rewind removed the triangle. Replaying the same close redrew it without a second popup. |

The SDK harness can observe a signal submission on a fresh replay pass. A repeat desktop popup is not guaranteed. Both directions reached the simulated SDK signal handler. Desktop testing did not cover the downside popup, live-feed notifications, sound, email, other operating systems or non-time bars. No trading performance is implied.

The tested build used `javac 26.0.2.1 --release 25` with lint warnings treated as errors. The desktop library emitted native-access and time-zone warnings during headless tests. The JAR contains only the manifest and study classes. Other JDK builds may produce different bytes.

| Tested file | SHA-256 |
| --- | --- |
| PopgunAlerts.jar (local build) | `bebbbe9c466d7d0f12910b567b7aa3be8627739f094d8a59e7d218a6706f8d1c` |
| Installed mwave_sdk.jar | `e38e24e53890ffa0bc4eefb4c956f1c4a7a112bb6354de58bbc17a5751bdea30` |

## MotiveWave references

[Custom study installation](https://docs.motivewave.com/knowledge-base/study/add-a-custom-study) · [Replay Mode](https://docs.motivewave.com/user-guide/replay-mode) · [SDK programming guide](https://www.motivewave.com/sdk/MotiveWave_SDK_Programming_Guide.md) · [SDK index](https://motivewave.com/llms.txt) · [Study](https://www.motivewave.com/sdk/api/study.md) · [Drawing](https://www.motivewave.com/sdk/api/draw.md) · [Signal API](https://www.motivewave.com/sdk/javadoc/com/motivewave/platform/sdk/common/DataContext.html#signal(int,java.lang.Object,java.lang.String,java.lang.Object))
