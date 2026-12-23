import AVFoundation
import SwiftUI

@MainActor final class Session: ObservableObject {
    let root: URL
    let model = Model.official
    @Published var ready = false
    @Published var project: Project?
    @Published var player = AVPlayer()
    @Published var size = CGSize(width: 720, height: 1280)
    @Published var status = ""
    @Published var progress = 0.0
    @Published var message = ""
    @Published var saved: URL?
    var job: Task<Void, Error>?

    init() {
        var folder = URL.applicationSupportDirectory.appendingPathComponent("Mimosa")
        root = folder
        do {
            try fm.createDirectory(at: folder, withIntermediateDirectories: true)
            var options = URLResourceValues()
            options.isExcludedFromBackup = true
            try folder.setResourceValues(options)
            try? fm.removeItem(at: folder.appendingPathComponent(model.name + ".import"))
            ready = model.ready(folder.appendingPathComponent(model.name))
            let path = folder.appendingPathComponent("project.json")
            if fm.fileExists(atPath: path.path) {
                let stored = try JSONDecoder().decode(Project.self, from: Data(contentsOf: path))
                try open(stored)
            }
        } catch { message = "Couldn’t open the saved project" }
    }

    private func open(_ value: Project) throws {
        let url = value.video(in: root)
        size = try Movie(url).size
        player = AVPlayer(url: url)
        project = value
        saved = nil
    }

    private func begin(_ label: String) -> ProgressHandler {
        player.pause()
        message = ""
        status = label
        progress = 0
        return { [weak self] value in
            Task { @MainActor in
                if self?.status == label { self?.progress = value }
            }
        }
    }

    func setup(_ source: URL? = nil) async {
        guard status.isEmpty else { return }
        let root = root, model = model, partial = root.appendingPathComponent("speech-model.tar.bz2.part")
        defer { job = nil; status = "" }
        do {
            if source == nil {
                let update = begin("Downloading model…")
                let download = Task.detached {
                    let resuming = partial.bytes > 0
                    do { try await Transfer(file: partial, progress: update).run() }
                    catch Failure.transfer where resuming && partial.bytes == 0 {
                        try Task.checkCancellation()
                        try await Transfer(file: partial, progress: update).run()
                    }
                }
                job = download
                try await download.value
                if download.isCancelled { throw CancellationError() }
            }
            let update = begin("Importing model…")
            let install = Task.detached {
                let scoped = source?.startAccessingSecurityScopedResource() ?? false
                defer { if scoped { source?.stopAccessingSecurityScopedResource() } }
                try model.install(source ?? partial, in: root, progress: update)
            }
            job = install
            try await install.value
            try? fm.removeItem(at: partial)
            ready = true
        } catch {
            if source == nil, case Failure.archive = error { try? fm.removeItem(at: partial) }
            if job?.isCancelled != true { message = "Couldn’t set up the model. Try again." }
        }
    }

    func importVideo(_ url: URL) async {
        guard status.isEmpty else { return }
        _ = begin("Importing video…")
        let root = root, name = "video-\(UUID().uuidString).mp4"
        let target = root.appendingPathComponent(name)
        do {
            try await Task.detached {
                let scoped = url.startAccessingSecurityScopedResource()
                defer { if scoped { url.stopAccessingSecurityScopedResource() } }
                try fm.copyItem(at: url, to: target)
                _ = try Movie(target)
            }.value
            let previous = project?.video(in: root)
            let next = Project(source: name)
            try next.save(in: root)
            try open(next)
            if let previous, previous.lastPathComponent.hasPrefix("video-") { try? fm.removeItem(at: previous) }
        } catch {
            try? fm.removeItem(at: target)
            status = ""
            message = "Choose a video with an audio track"
            return
        }
        await transcribe()
    }

    func transcribe() async {
        guard var current = project else { return }
        let update = begin("Transcribing…")
        defer { status = "" }
        let url = current.video(in: root), folder = root.appendingPathComponent(model.name)
        do {
            current.segments = try await Task.detached { try Movie(url).transcribe(model: folder, progress: update) }.value
            project = current
            try current.save(in: root)
        } catch { message = "Couldn’t transcribe or save this video" }
    }

    func edit(_ index: Int, _ text: String) {
        guard var value = project, value.segments.indices.contains(index) else { return }
        value.segments[index].text = text
        value.revision += 1
        saved = nil
        project = value
        do { try value.save(in: root); message = "" }
        catch { message = "Couldn’t save the transcript" }
    }

    func export() async {
        guard status.isEmpty, let value = project else { return }
        let update = begin("Exporting…")
        defer { status = "" }
        let input = value.video(in: root)
        var output = root.appendingPathComponent("Mimosa-\(UUID().uuidString).mp4")
        do {
            try await Task.detached { [output] in try await Movie(input).export(value.segments, to: output, progress: update) }.value
            var options = URLResourceValues()
            options.isExcludedFromBackup = true
            try output.setResourceValues(options)
            let published = URL.documentsDirectory.appendingPathComponent(output.lastPathComponent)
            try fm.moveItem(at: output, to: published)
            saved = published
        } catch Failure.size { message = "Couldn’t export under 100 MB" }
        catch { try? fm.removeItem(at: output); message = "Couldn’t export this video" }
    }
}
