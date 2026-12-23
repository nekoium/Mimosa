#if SMOKE && targetEnvironment(simulator)
import AVFoundation
import Foundation

// Only compiled for the dedicated simulator test bundle. No transcript or path logging.
enum Smoke {
    @MainActor static func run(_ session: Session) async {
        guard Bundle.main.bundleIdentifier == "dev.nekoium.mimosa.smoke",
              ProcessInfo.processInfo.arguments.contains("--synthetic") else { return }
        let documents = URL.documentsDirectory
        var stage = "start"
        func record(_ label: String) throws {
            stage = label
            try Data(label.utf8).write(to: documents.appendingPathComponent("state"), options: .atomic)
        }
        do {
            try record("archive rejection")
            let invalid = documents.appendingPathComponent("invalid.tar.bz2")
            try Data("invalid".utf8).write(to: invalid)
            await session.setup(invalid)
            guard !session.ready, !fm.fileExists(atPath: session.root.appendingPathComponent(session.model.name + ".import").path) else { throw Failure.archive }
            try record("model import")
            let archive = documents.appendingPathComponent("model.tar.bz2")
            await session.setup(archive)
            guard session.ready, archive.bytes > 0 else { throw Failure.archive }
            try record("local recognition")
            await session.importVideo(documents.appendingPathComponent("demo.mp4"))
            guard let first = session.project?.segments.first, !first.text.isEmpty else { throw Failure.speech }
            try record("edit and reopen")
            session.edit(0, "Hello, Mimosa! 你好")
            let reopened = Session()
            guard reopened.project?.segments.first?.text == "Hello, Mimosa! 你好",
                  reopened.project?.segments.first?.original == first.original, reopened.project?.revision == 1,
                  reopened.ready else { throw Failure.media }
            try record("export")
            await session.export()
            guard let file = session.saved, file.bytes > 0, file.bytes < 100_000_000 else { throw Failure.size }
            let result = try Movie(file)
            guard result.size == session.size else { throw Failure.media }
            try fm.copyItem(at: file, to: documents.appendingPathComponent("result.mp4"))
            session.edit(0, "Second revision")
            guard session.saved == nil else { throw Failure.media }
            try record("PASS")
        } catch { try? record("FAIL: " + stage) }
    }
}
#endif
