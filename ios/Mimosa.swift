import SwiftUI
import AVKit
import UniformTypeIdentifiers

@main struct Mimosa: App {
    var body: some Scene { WindowGroup { Editor().preferredColorScheme(.light) } }
}

private let accent = Color(red: 48/255, green: 92/255, blue: 117/255)
private let muted = Color(red: 100/255, green: 113/255, blue: 126/255)

struct Pill: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.font(.subheadline.weight(.semibold)).foregroundStyle(.white)
            .padding(.horizontal, 20).frame(minHeight: 48).background(accent, in: Capsule())
            .opacity(configuration.isPressed ? 0.7 : 1)
    }
}

struct Editor: View {
    @StateObject private var session = Session()
    @State private var picker = false
    @State private var help = false
    @State private var showExport = false
    @FocusState private var typing: Bool
    @Environment(\.openURL) private var openURL
    private var busy: Bool { !session.status.isEmpty }

    var body: some View {
        GeometryReader { geometry in
            VStack(spacing: 0) {
                HStack {
                    Text("Mimosa").font(.system(size: 24, weight: .semibold))
                    Spacer()
                    if session.ready && session.project != nil && !busy {
                        if typing { Button("Done") { typing = false } }
                        else { Button("Change video") { picker = true } }
                    }
                }.padding(.horizontal, 20).frame(height: 72)
                if session.ready, let project = session.project {
                    Preview(player: session.player, segments: project.segments, size: session.size)
                        .frame(height: typing ? 140 : min(geometry.size.height * 0.42, 390))
                        .clipShape(RoundedRectangle(cornerRadius: 8)).padding(.horizontal, 16)
                        .disabled(busy)
                    if busy { Spacer(); processing; Spacer() }
                    else if project.segments.isEmpty {
                        Spacer(); Button("Transcribe") { Task { await session.transcribe() } }.buttonStyle(Pill()); Spacer()
                    } else { manuscript(project) }
                } else {
                    Spacer()
                    if busy { processing }
                    else if session.ready { Button("Import video") { picker = true }.buttonStyle(Pill()) }
                    else { setup }
                    Spacer()
                }
                if !session.message.isEmpty {
                    Text(session.message).font(.subheadline).foregroundStyle(.red).padding()
                }
            }.frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .foregroundStyle(Color(red: 32/255, green: 44/255, blue: 56/255)).tint(accent)
        .background(Color(red: 247/255, green: 248/255, blue: 250/255).ignoresSafeArea())
        .fullScreenCover(isPresented: $showExport) {
            if let saved = session.saved { ExportPreview(url: saved) }
        }
        .fileImporter(isPresented: $picker, allowedContentTypes: session.ready ? [.movie] : [.item]) { result in
            switch result {
            case .success(let url): Task {
                if session.ready { await session.importVideo(url) } else { await session.setup(url) }
            }
            case .failure: session.message = "Couldn’t open the selected file"
            }
        }
        #if SMOKE
        .task { await Smoke.run(session) }
        #endif
    }

    var setup: some View {
        VStack(spacing: 8) {
            Button("Download speech model") { Task { await session.setup() } }.buttonStyle(Pill())
            HStack(spacing: 0) {
                Button("Import model from file") { picker = true }
                Button { help = true } label: {
                    Image(systemName: "questionmark.circle").foregroundStyle(muted).frame(width: 48, height: 48)
                }.accessibilityLabel("Model file help").popover(isPresented: $help) {
                    VStack(alignment: .leading, spacing: 16) {
                        Text("Choose \(session.model.source.lastPathComponent) (about 879 MB). Allow 1.9 GB free during setup.")
                        Button("Download in browser") {
                            help = false
                            openURL(session.model.source) { if !$0 { session.message = "No browser found" } }
                        }
                    }.font(.subheadline).padding().frame(width: 300).presentationCompactAdaptation(.popover)
                }
            }.font(.subheadline)
        }
    }

    var processing: some View {
        VStack(spacing: 14) {
            Text(session.status).font(.subheadline)
            if session.progress > 0 {
                ProgressView(value: session.progress)
                Text(session.progress, format: .percent.precision(.fractionLength(0))).font(.caption.monospacedDigit())
            } else { ProgressView() }
            if !session.ready {
                Button(session.status.hasPrefix("Downloading") ? "Pause" : "Cancel") { session.job?.cancel() }
            }
        }.frame(maxWidth: 260)
    }

    func manuscript(_ project: Project) -> some View {
        VStack(spacing: 0) {
            HStack {
                Text("Transcript").font(.system(size: 18, weight: .semibold))
                Spacer()
                Button("Export video") { typing = false; Task { await session.export() } }.buttonStyle(Pill())
            }.padding(.vertical, 10)
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(project.segments.indices, id: \.self) { index in
                        Divider()
                        let start = project.segments[index].start
                        HStack(alignment: .firstTextBaseline, spacing: 14) {
                            Button(String(format: "%02d:%02d", Int(start) / 60, Int(start) % 60)) {
                                session.player.seek(to: CMTime(seconds: start, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
                                session.player.play()
                            }.font(.caption.monospacedDigit()).foregroundStyle(muted).frame(minHeight: 44)
                            TextField("Caption", text: Binding(get: { project.segments[index].text },
                                set: { session.edit(index, $0) }), axis: .vertical)
                                .accessibilityIdentifier("segment-\(index)")
                                .focused($typing).font(.system(size: 17)).lineSpacing(7).padding(.vertical, 12)
                        }
                    }
                }
            }.scrollDismissesKeyboard(.interactively)
            if let saved = session.saved {
                HStack(spacing: 20) {
                    Text("Video saved"); Spacer()
                    Button("Open") { session.player.pause(); showExport = true }
                    ShareLink("Share", item: saved)
                }.font(.subheadline).frame(height: 54)
            }
        }.padding(.horizontal, 20)
    }
}

private struct ExportPreview: View {
    @Environment(\.dismiss) private var dismiss
    @State private var player: AVPlayer

    init(url: URL) { _player = State(initialValue: AVPlayer(url: url)) }

    var body: some View {
        VStack {
            HStack {
                Spacer()
                Button("Done") { dismiss() }.padding()
            }
            VideoPlayer(player: player).accessibilityIdentifier("export-preview")
        }
        .background(.black).tint(.white)
        .onDisappear { player.pause() }
    }
}

struct Preview: UIViewControllerRepresentable {
    let player: AVPlayer
    let segments: [Segment]
    let size: CGSize
    func makeCoordinator() -> Coordinator { Coordinator() }
    func makeUIViewController(context: Context) -> AVPlayerViewController {
        let controller = AVPlayerViewController()
        controller.allowsPictureInPicturePlayback = false
        controller.view.backgroundColor = UIColor(red: 233/255, green: 237/255, blue: 242/255, alpha: 1)
        controller.contentOverlayView?.addSubview(context.coordinator.overlay)
        return controller
    }
    func updateUIViewController(_ controller: AVPlayerViewController, context: Context) {
        let owner = context.coordinator
        if controller.player !== player {
            owner.stop()
            controller.player = player
            owner.player = player
            owner.observer = player.addPeriodicTimeObserver(forInterval: CMTime(value: 1, timescale: 30), queue: .main) { [weak owner] time in
                owner?.draw(time.seconds)
            }
        }
        owner.captions = Captions(segments, size: size)
        owner.index = nil
        owner.overlay.image = nil
        owner.draw(player.currentTime().seconds)
    }
    final class Coordinator {
        let overlay = UIImageView()
        var player: AVPlayer?, observer: Any?, captions: Captions?, index: Int?
        init() {
            overlay.contentMode = .scaleAspectFit
            overlay.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        }
        func draw(_ time: Double) {
            guard let captions else { return }
            overlay.frame = overlay.superview?.bounds ?? .zero
            let next = captions.cues.firstIndex { $0.start <= time && time < $0.end }
            if next != index {
                index = next
                overlay.image = next.map { captions.image(captions.cues[$0]) }
            }
        }
        func stop() { if let observer { player?.removeTimeObserver(observer) }; observer = nil }
        deinit { stop() }
    }
}
