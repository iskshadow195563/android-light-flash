# Pulse Flash for iOS

SwiftUI + AVFoundation iPhone version of Pulse Flash.

## Features

- Flash, screen, or flash+screen synchronized strobe
- 1-20 Hz frequency control
- 20-80% duty cycle control
- Full-screen white/black screen strobe with tap-to-stop
- Steady flashlight mode

## Requirements

- macOS with Xcode 15 or newer
- Physical iPhone running iOS 16 or newer
- Apple Developer account/team for device signing

The iOS Simulator has no physical torch, so it can only preview the UI.

## Build

```bash
open PulseFlash.xcodeproj
```

Then choose the `PulseFlash` scheme and run on a connected iPhone. If Xcode reports a signing error, select the `PulseFlash` target and set your Team under Signing & Capabilities.

## Safety

Strobe light can cause discomfort, migraine, or photosensitive seizure responses. Do not aim it close to eyes, drivers, animals, or reflective surfaces.
