import AVFoundation
import UIKit

actor TorchDriver {
    private let device: AVCaptureDevice?

    init() {
        device = AVCaptureDevice.default(.builtInWideAngleCamera, for: .video, position: .back)
            ?? AVCaptureDevice.default(for: .video)
    }

    var hasTorch: Bool {
        device?.hasTorch == true
    }

    func setTorch(_ enabled: Bool) throws {
        guard let device, device.hasTorch else {
            throw TorchError.noTorch
        }

        try device.lockForConfiguration()
        defer { device.unlockForConfiguration() }

        if enabled {
            try device.setTorchModeOn(level: min(AVCaptureDevice.maxAvailableTorchLevel, 1.0))
        } else {
            device.torchMode = .off
        }
    }
}

enum TorchError: LocalizedError {
    case noTorch
    case denied

    var errorDescription: String? {
        switch self {
        case .noTorch:
            return "This iPhone does not report a controllable flashlight."
        case .denied:
            return "Camera permission is required to control the flashlight."
        }
    }
}

enum LightSource: String, CaseIterable, Identifiable {
    case torch = "Flash"
    case screen = "Screen"
    case both = "Both"

    var id: String { rawValue }

    var usesTorch: Bool {
        self == .torch || self == .both
    }

    var usesScreen: Bool {
        self == .screen || self == .both
    }
}

@MainActor
final class TorchController: ObservableObject {
    @Published var frequencyHz: Double = 8
    @Published var dutyPercent: Double = 50
    @Published var lightSource: LightSource = .torch
    @Published private(set) var isStrobing = false
    @Published private(set) var isTorchOn = false
    @Published private(set) var isScreenBright = false
    @Published private(set) var hasTorch = false
    @Published private(set) var permissionGranted = false
    @Published var keepScreenAwake = true {
        didSet { syncIdleTimer() }
    }
    @Published var errorMessage: String?

    private let driver = TorchDriver()
    private var strobeTask: Task<Void, Never>?

    init() {
        Task {
            await refreshAvailability()
        }
    }

    deinit {
        strobeTask?.cancel()
        Task { [driver] in
            try? await driver.setTorch(false)
        }
    }

    var modeName: String {
        if frequencyHz <= 4 {
            return "Soft pulse"
        }
        if frequencyHz <= 11 {
            return "Signal strobe"
        }
        return "High strobe"
    }

    var statusTitle: String {
        if lightSource.usesTorch && !permissionGranted {
            return "Camera permission needed"
        }
        if lightSource.usesTorch && !hasTorch {
            return "No controllable flash"
        }
        if isStrobing {
            return "Strobe running"
        }
        if isTorchOn {
            return "Steady light mode"
        }
        return "Flash is ready"
    }

    var statusDetail: String {
        if let errorMessage {
            return errorMessage
        }
        if lightSource.usesTorch && !permissionGranted {
            return "iOS needs camera permission before the app can control the rear flash."
        }
        if lightSource.usesTorch && !hasTorch {
            return "Use a physical iPhone with a rear flash. The iOS Simulator cannot strobe."
        }
        if isStrobing {
            return "Currently \(Int(frequencyHz)) Hz with \(Int(dutyPercent))% duty. Source: \(lightSource.rawValue). Leaving the app turns the strobe off."
        }
        if isTorchOn {
            return "The flashlight is on continuously. Tap steady mode again to turn it off."
        }
        if lightSource == .screen {
            return "Using full-screen white/black flashing. Tap anywhere during strobe to stop."
        }
        return "Using the rear flash. High-frequency output depends on device hardware and thermal limits."
    }

    var canStartStrobe: Bool {
        lightSource.usesScreen || (permissionGranted && hasTorch)
    }

    func refreshAvailability() async {
        hasTorch = await driver.hasTorch
        permissionGranted = AVCaptureDevice.authorizationStatus(for: .video) == .authorized
    }

    func requestPermission() {
        Task {
            _ = await ensurePermission()
        }
    }

    func startStrobe() {
        Task {
            if lightSource.usesTorch {
                guard await ensurePermission() else { return }
            }
            guard !lightSource.usesTorch || await driver.hasTorch else {
                hasTorch = false
                errorMessage = TorchError.noTorch.localizedDescription
                return
            }

            strobeTask?.cancel()
            errorMessage = nil
            isStrobing = true
            isScreenBright = false
            syncIdleTimer()
            let selectedSource = lightSource

            strobeTask = Task.detached(priority: .userInitiated) { [driver, selectedSource, weak self] in
                var shouldTurnOn = true

                while !Task.isCancelled {
                    if selectedSource.usesTorch {
                        do {
                            try await driver.setTorch(shouldTurnOn)
                            await MainActor.run {
                                self?.isTorchOn = shouldTurnOn
                                self?.errorMessage = nil
                            }
                        } catch {
                            await MainActor.run {
                                self?.fail(with: error)
                            }
                            break
                        }
                    }

                    if selectedSource.usesScreen {
                        await MainActor.run {
                            self?.isScreenBright = shouldTurnOn
                        }
                    }

                    let timing = await MainActor.run {
                        let frequency = self?.frequencyHz ?? 8
                        let duty = self?.dutyPercent ?? 50
                        return Self.strobeDelay(frequencyHz: frequency, dutyPercent: duty, torchOn: shouldTurnOn)
                    }

                    try? await Task.sleep(nanoseconds: timing)
                    shouldTurnOn.toggle()
                }

                try? await driver.setTorch(false)
                await MainActor.run {
                    self?.isTorchOn = false
                    self?.isScreenBright = false
                }
            }
        }
    }

    func stopStrobe() {
        strobeTask?.cancel()
        strobeTask = nil
        isStrobing = false
        isScreenBright = false
        Task {
            try? await driver.setTorch(false)
            await MainActor.run {
                isTorchOn = false
                isScreenBright = false
                syncIdleTimer()
            }
        }
    }

    func toggleSteadyTorch() {
        Task {
            guard await ensurePermission() else { return }
            if isStrobing {
                stopStrobe()
            }

            do {
                let nextValue = !isTorchOn
                try await driver.setTorch(nextValue)
                isTorchOn = nextValue
                errorMessage = nil
                syncIdleTimer()
            } catch {
                fail(with: error)
            }
        }
    }

    func applyPreset(frequency: Double, duty: Double) {
        frequencyHz = min(20, max(1, frequency))
        dutyPercent = min(80, max(20, duty))
    }

    func applySource(_ source: LightSource) {
        lightSource = source
        if isStrobing {
            stopStrobe()
        }
        isScreenBright = false
    }

    func shutDown() {
        stopStrobe()
    }

    private func ensurePermission() async -> Bool {
        switch AVCaptureDevice.authorizationStatus(for: .video) {
        case .authorized:
            permissionGranted = true
            return true
        case .notDetermined:
            let granted = await AVCaptureDevice.requestAccess(for: .video)
            permissionGranted = granted
            errorMessage = granted ? nil : TorchError.denied.localizedDescription
            return granted
        default:
            permissionGranted = false
            errorMessage = TorchError.denied.localizedDescription
            return false
        }
    }

    private func fail(with error: Error) {
        errorMessage = error.localizedDescription
        isStrobing = false
        isTorchOn = false
        isScreenBright = false
        syncIdleTimer()
    }

    private func syncIdleTimer() {
        UIApplication.shared.isIdleTimerDisabled = keepScreenAwake && (isStrobing || isTorchOn || isScreenBright)
    }

    private static func strobeDelay(frequencyHz: Double, dutyPercent: Double, torchOn: Bool) -> UInt64 {
        let period = max(0.05, 1.0 / max(1, min(20, frequencyHz)))
        let duty = max(0.2, min(0.8, dutyPercent / 100.0))
        let seconds = torchOn ? period * duty : period * (1.0 - duty)
        return UInt64(max(0.01, seconds) * 1_000_000_000)
    }
}
