import SwiftUI

struct ContentView: View {
    @StateObject private var torch = TorchController()

    var body: some View {
        ZStack {
            ScrollView {
                VStack(spacing: 18) {
                    header
                    statusCard
                    safetyCard
                    mainToggle
                    controlsCard
                    keepAwakeCard
                    steadyButton
                    compatibilityNote
                }
                .padding(.horizontal, 24)
                .padding(.top, 28)
                .padding(.bottom, 32)
            }
            .background(AppColor.background.ignoresSafeArea())

            if torch.isStrobing && torch.lightSource.usesScreen {
                (torch.isScreenBright ? Color.white : Color.black)
                    .ignoresSafeArea()
                    .onTapGesture {
                        torch.stopStrobe()
                    }
                    .accessibilityLabel("Screen strobe overlay. Tap to stop.")
            }
        }
        .tint(AppColor.primary)
        .task {
            await torch.refreshAvailability()
        }
        .onDisappear {
            torch.shutDown()
        }
    }

    private var header: some View {
        HStack(spacing: 16) {
            ZStack {
                Circle()
                    .fill(AppColor.primary)
                Image(systemName: "bolt.fill")
                    .font(.system(size: 30, weight: .bold))
                    .foregroundStyle(.white)
            }
            .frame(width: 56, height: 56)

            VStack(alignment: .leading, spacing: 3) {
                Text("Pulse Flash")
                    .font(.system(size: 30, weight: .semibold, design: .default))
                    .foregroundStyle(AppColor.textPrimary)
                Text("iPhone flashlight strobe")
                    .font(.subheadline)
                    .foregroundStyle(AppColor.textSecondary)
            }

            Spacer()
        }
    }

    private var statusCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(torch.statusTitle)
                .font(.headline)
                .foregroundStyle(AppColor.textPrimary)
            Text(torch.statusDetail)
                .font(.subheadline)
                .foregroundStyle(AppColor.textSecondary)
                .fixedSize(horizontal: false, vertical: true)

            if torch.lightSource.usesTorch && !torch.permissionGranted {
                Button {
                    torch.requestPermission()
                } label: {
                    Label("Allow Camera Permission", systemImage: "camera.fill")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(PrimaryButtonStyle())
                .padding(.top, 6)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(18)
        .background(CardBackground())
    }

    private var safetyCard: some View {
        HStack(alignment: .top, spacing: 10) {
            Image(systemName: "exclamationmark.triangle.fill")
                .foregroundStyle(AppColor.warningText)
                .padding(.top, 1)
            Text("Strobe light can cause discomfort, migraine, or photosensitive seizure responses. Do not aim it close to eyes, drivers, animals, or reflective surfaces.")
                .font(.footnote)
                .foregroundStyle(AppColor.warningText)
                .fixedSize(horizontal: false, vertical: true)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(14)
        .background(
            RoundedRectangle(cornerRadius: 12, style: .continuous)
                .fill(AppColor.warningSurface)
                .overlay(
                    RoundedRectangle(cornerRadius: 12, style: .continuous)
                        .stroke(Color(red: 0.96, green: 0.84, blue: 0.55), lineWidth: 1)
                )
        )
    }

    private var mainToggle: some View {
        Button {
            torch.isStrobing ? torch.stopStrobe() : torch.startStrobe()
        } label: {
            ZStack {
                Circle()
                    .fill(torch.isStrobing ? AppColor.primary : AppColor.surface)
                    .overlay(
                        Circle()
                            .stroke(AppColor.primary, lineWidth: torch.isStrobing ? 0 : 2)
                    )
                    .shadow(color: Color.black.opacity(0.12), radius: 18, x: 0, y: 8)

                VStack(spacing: 8) {
                    Image(systemName: torch.isStrobing ? "stop.fill" : "bolt.fill")
                        .font(.system(size: 38, weight: .semibold))
                    Text(torch.isStrobing ? "Stop" : "Start\nStrobe")
                        .font(.system(size: 28, weight: .semibold))
                        .multilineTextAlignment(.center)
                }
                .foregroundStyle(torch.isStrobing ? .white : AppColor.primary)
            }
            .frame(width: 196, height: 196)
            .padding(.vertical, 8)
        }
        .disabled(!torch.canStartStrobe)
        .opacity(torch.canStartStrobe ? 1 : 0.45)
        .accessibilityLabel(torch.isStrobing ? "Stop strobe" : "Start strobe")
    }

    private var controlsCard: some View {
        VStack(alignment: .leading, spacing: 18) {
            Text("Mode: \(torch.modeName)")
                .font(.headline)
                .foregroundStyle(AppColor.textPrimary)

            VStack(alignment: .leading, spacing: 8) {
                Text("Light source")
                    .font(.subheadline)
                    .foregroundStyle(AppColor.textPrimary)

                HStack(spacing: 8) {
                    ForEach(LightSource.allCases) { source in
                        sourceButton(source)
                    }
                }
            }

            VStack(spacing: 8) {
                HStack {
                    Text("Frequency")
                    Spacer()
                    Text("\(Int(torch.frequencyHz)) Hz")
                        .fontWeight(.semibold)
                        .foregroundStyle(AppColor.primary)
                }
                .font(.subheadline)

                Slider(value: $torch.frequencyHz, in: 1...20, step: 1)

                HStack(spacing: 8) {
                    presetButton(title: "Soft 3Hz", frequency: 3, duty: 45)
                    presetButton(title: "Signal 8Hz", frequency: 8, duty: 50)
                    presetButton(title: "Burst 15Hz", frequency: 15, duty: 55)
                }
            }

            VStack(spacing: 8) {
                HStack {
                    Text("Duty cycle")
                    Spacer()
                    Text("\(Int(torch.dutyPercent))%")
                        .fontWeight(.semibold)
                        .foregroundStyle(AppColor.primary)
                }
                .font(.subheadline)

                Slider(value: $torch.dutyPercent, in: 20...80, step: 1)
            }
        }
        .foregroundStyle(AppColor.textPrimary)
        .padding(18)
        .background(CardBackground())
    }

    private var keepAwakeCard: some View {
        Toggle(isOn: $torch.keepScreenAwake) {
            VStack(alignment: .leading, spacing: 3) {
                Text("Keep screen awake")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(AppColor.textPrimary)
                Text("Prevents sleep while strobe or steady light is active.")
                    .font(.caption)
                    .foregroundStyle(AppColor.textSecondary)
            }
        }
        .padding(.horizontal, 18)
        .padding(.vertical, 14)
        .background(CardBackground())
    }

    private var steadyButton: some View {
        Button {
            torch.toggleSteadyTorch()
        } label: {
            Label(torch.isTorchOn && !torch.isStrobing ? "Turn off steady flashlight" : "Turn on steady flashlight", systemImage: "lightbulb.fill")
                .frame(maxWidth: .infinity)
        }
        .buttonStyle(SecondaryButtonStyle())
        .disabled(!torch.permissionGranted || !torch.hasTorch)
        .opacity((torch.permissionGranted && torch.hasTorch) ? 1 : 0.45)
    }

    private var compatibilityNote: some View {
        Text("Compatible with iOS 16+ on physical iPhones with a rear torch. Screen strobe works without camera hardware. Actual high-frequency output depends on device hardware and thermal protection.")
            .font(.caption)
            .foregroundStyle(AppColor.textSecondary)
            .multilineTextAlignment(.center)
            .fixedSize(horizontal: false, vertical: true)
            .padding(.top, 2)
    }

    private func presetButton(title: String, frequency: Double, duty: Double) -> some View {
        let selected = Int(torch.frequencyHz) == Int(frequency)

        return Button {
            torch.applyPreset(frequency: frequency, duty: duty)
        } label: {
            Text(title)
                .font(.caption.weight(.semibold))
                .lineLimit(1)
                .minimumScaleFactor(0.82)
                .frame(maxWidth: .infinity, minHeight: 44)
        }
        .buttonStyle(ChipButtonStyle(selected: selected))
    }

    private func sourceButton(_ source: LightSource) -> some View {
        Button {
            torch.applySource(source)
        } label: {
            Text(source.rawValue)
                .font(.caption.weight(.semibold))
                .lineLimit(1)
                .frame(maxWidth: .infinity, minHeight: 44)
        }
        .buttonStyle(ChipButtonStyle(selected: torch.lightSource == source))
        .disabled(torch.isStrobing)
    }
}

private enum AppColor {
    static let background = Color(red: 0.973, green: 0.980, blue: 0.992)
    static let surface = Color.white
    static let surfaceVariant = Color(red: 0.918, green: 0.945, blue: 0.984)
    static let primary = Color(red: 0.043, green: 0.341, blue: 0.816)
    static let textPrimary = Color(red: 0.122, green: 0.122, blue: 0.122)
    static let textSecondary = Color(red: 0.373, green: 0.388, blue: 0.408)
    static let outline = Color(red: 0.855, green: 0.863, blue: 0.878)
    static let warningSurface = Color(red: 1.000, green: 0.973, blue: 0.882)
    static let warningText = Color(red: 0.478, green: 0.310, blue: 0.000)
}

private struct CardBackground: View {
    var body: some View {
        RoundedRectangle(cornerRadius: 16, style: .continuous)
            .fill(AppColor.surface)
            .overlay(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .stroke(AppColor.outline, lineWidth: 1)
            )
            .shadow(color: Color.black.opacity(0.06), radius: 10, x: 0, y: 3)
    }
}

private struct PrimaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(.white)
            .padding(.vertical, 14)
            .background(
                Capsule()
                    .fill(AppColor.primary.opacity(configuration.isPressed ? 0.82 : 1))
            )
    }
}

private struct SecondaryButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .foregroundStyle(AppColor.primary)
            .padding(.vertical, 15)
            .background(
                Capsule()
                    .fill(AppColor.surface)
                    .overlay(Capsule().stroke(AppColor.primary, lineWidth: 1))
                    .opacity(configuration.isPressed ? 0.82 : 1)
            )
    }
}

private struct ChipButtonStyle: ButtonStyle {
    let selected: Bool

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .foregroundStyle(selected ? .white : AppColor.primary)
            .background(
                Capsule()
                    .fill(selected ? AppColor.primary : AppColor.surfaceVariant)
                    .opacity(configuration.isPressed ? 0.82 : 1)
            )
    }
}

#Preview {
    ContentView()
}
