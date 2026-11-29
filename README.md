# Rally 3D (Android Edition)

A faithful Android recreation of the classic 2005–2006 Nokia J2ME **Rally 3D** racing game, built in Kotlin with OpenGL ES 2.0, procedural retro textures, and synthesized retro audio.

## Features
- **4 Classic Rally Cars:** *Good Oldie*, *Red Danger*, *Azure Racer*, and *Fast Racer* (unlocked through Championship points)
- **12 Stages:** *Grassy Plains*, *Sandstorm Speed*, *Night Race*, *Morning Frost*, *Haze*, *Blizzard Passage*, *Dark Hill*, *Dirt Road*, *Northern Summer*, *Frosty Forest*, *Sand Cliff*, and *Green Mountain*
- **Modes:** Championship, Time Trial, Quick Race, and 3D Showroom Garage
- **Retro J2ME Presentation:** Short-draw-distance weather fog, night headlight cones & reflector posts, crossed-quad roadside trees, red-white corner barriers, turn chevron signs, top-down minimap, digital speedometer + RPM bar, and multi-touch/tilt controls.

## Building the APK via GitHub Actions
Push this repository to GitHub (`main` branch). The workflow in `.github/workflows/build-apk.yml` automatically builds `rally-3d-android-debug.apk`, uploads it as a build artifact, and publishes a GitHub Release.
