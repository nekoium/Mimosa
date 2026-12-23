#if SMOKE && targetEnvironment(simulator)
import AVFoundation
import Foundation

// Only compiled for the dedicated simulator test bundle. No transcript or path logging.
enum Smoke {
    enum Check: String, Error {
        case invalidAccepted, setupFailed, emptyRecognition, invalidTiming, editLost, projectLost
        case missingExport, exportSize, geometry, duration, codec, videoDecode, audioDecode, silent, staleExport
        case captionMissing, captionUnreadable, coverage, failedRecovery, cancelledSetup
    }

    // Compare opaque white glyph interiors of the edit against actual decoded pixels.
    static func verifyCaption(_ pixels: CVPixelBuffer, captions: Captions, cue: Cue) throws {
        let width = CVPixelBufferGetWidth(pixels), height = CVPixelBufferGetHeight(pixels)
        guard let image = captions.image(cue).cgImage,
              let bitmap = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8,
                  bytesPerRow: width * 4, space: CGColorSpaceCreateDeviceRGB(),
                  bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue),
              let data = bitmap.data else { throw Check.captionMissing }
        bitmap.draw(image, in: CGRect(origin: .zero, size: captions.size))
        guard CVPixelBufferLockBaseAddress(pixels, .readOnly) == kCVReturnSuccess else { throw Check.videoDecode }
        defer { CVPixelBufferUnlockBaseAddress(pixels, .readOnly) }
        guard let output = CVPixelBufferGetBaseAddress(pixels) else { throw Check.videoDecode }
        let row = CVPixelBufferGetBytesPerRow(pixels)
        var white = 0, matched = 0
        for y in (height * 3 / 4)..<height {
            for x in 0..<width where data.load(fromByteOffset: (width * y + x) * 4, as: UInt8.self) > 220 {
                white += 1
                if output.load(fromByteOffset: row * y + x * 4 + 1, as: UInt8.self) > 185 { matched += 1 }
            }
        }
        guard white > 20, matched * 10 >= white * 8 else { throw Check.captionUnreadable }
    }

    // Metadata alone can describe an MP4 whose actual media is missing or unreadable.
    static func decode(_ url: URL, source: URL, edited: Segment) throws -> (frames: Int, audioSamples: Int) {
        let result = try Movie(url), input = try Movie(source)
        guard result.video.naturalSize == input.size, result.video.preferredTransform.isIdentity else { throw Check.geometry }
        guard abs(result.duration - input.duration) < 0.1 else { throw Check.duration }
        guard let v = result.video.formatDescriptions.first, let a = result.audio.formatDescriptions.first,
              CMFormatDescriptionGetMediaSubType(v as! CMFormatDescription) == kCMVideoCodecType_H264,
              CMFormatDescriptionGetMediaSubType(a as! CMFormatDescription) == kAudioFormatMPEG4AAC else { throw Check.codec }

        let reader = try AVAssetReader(asset: result.asset)
        let frames = AVAssetReaderTrackOutput(track: result.video, outputSettings: [
            kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA
        ])
        guard reader.canAdd(frames) else { throw Check.videoDecode }
        reader.add(frames)
        guard reader.startReading() else { throw Check.videoDecode }
        let captions = Captions([edited], size: input.size)
        guard let cue = captions.cues.first else { throw Check.captionMissing }
        var count = 0, last = 0.0, checked = false
        while let frame = frames.copyNextSampleBuffer() {
            guard let pixels = frame.imageBuffer, CVPixelBufferGetWidth(pixels) == Int(input.size.width),
                  CVPixelBufferGetHeight(pixels) == Int(input.size.height) else { throw Check.videoDecode }
            count += 1
            last = frame.presentationTimeStamp.seconds
            if !checked, last >= cue.start, last < cue.end {
                try verifyCaption(pixels, captions: captions, cue: cue)
                checked = true
            }
        }
        guard checked else { throw Check.captionMissing }
        guard reader.status == .completed, count > 1, last > input.duration - 0.2 else { throw Check.videoDecode }

        let audioReader = try AVAssetReader(asset: result.asset)
        let audio = try result.pcm(audioReader, rate: 16000, channels: 1)
        guard audioReader.startReading() else { throw Check.audioDecode }
        var samples = 0, audible = false
        while let buffer = audio.copyNextSampleBuffer() {
            try withExtendedLifetime(buffer) {
                let pcm = try Movie.samples(buffer)
                samples += pcm.count
                audible = audible || pcm.contains { abs($0) > 0.001 }
            }
        }
        guard audioReader.status == .completed, samples > 0 else { throw Check.audioDecode }
        guard audible else { throw Check.silent }
        return (count, samples)
    }

    @MainActor static func run(_ session: Session) async {
        guard Bundle.main.bundleIdentifier == "dev.nekoium.mimosa.smoke",
              ProcessInfo.processInfo.arguments.contains("--synthetic") else { return }
        let documents = URL.documentsDirectory
        var stage = "start", history = ""
        func record(_ label: String) throws {
            stage = label
            history += label + "\n"
            try Data(history.utf8).write(to: documents.appendingPathComponent("stages.log"), options: .atomic)
            try Data(label.utf8).write(to: documents.appendingPathComponent("state"), options: .atomic)
        }
        do {
            try record("offline transfer: pause, disconnect, 503, 200, 206, 416, length and range mismatch")
            try await TransferSmoke.run(in: session.root)
            try record("archive rejection")
            let invalid = documents.appendingPathComponent("invalid.tar.bz2")
            try Data("invalid".utf8).write(to: invalid)
            await session.setup(invalid)
            guard !session.ready, !session.message.isEmpty,
                  !fm.fileExists(atPath: session.root.appendingPathComponent(session.model.name + ".import").path) else { throw Check.invalidAccepted }
            try record("model import")
            let archive = documents.appendingPathComponent("model.tar.bz2")
            try record("cancel setup and remove staging")
            let setup = Task { await session.setup(archive) }
            for _ in 0..<400 where session.progress == 0 && !session.ready { try await Task.sleep(nanoseconds: 10_000_000) }
            guard session.progress > 0, session.job != nil else { throw Check.cancelledSetup }
            session.job?.cancel()
            await setup.value
            guard !session.ready, session.message.isEmpty, archive.bytes > 0,
                  !fm.fileExists(atPath: session.root.appendingPathComponent(session.model.name + ".import").path) else { throw Check.cancelledSetup }
            try record("resume setup from local archive")
            await session.setup(archive)
            guard session.ready, archive.bytes > 0 else { throw Check.setupFailed }
            try record("local recognition")
            let source = documents.appendingPathComponent("demo.mp4")
            await session.importVideo(source)
            guard session.message.isEmpty, let first = session.project?.segments.first,
                  first.text == first.original, first.text.contains(where: { $0.isLetter || $0.isNumber }),
                  !first.text.replacingOccurrences(of: "<asr_text>", with: "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
            else { throw Check.emptyRecognition }
            guard first.start.isFinite, first.end.isFinite, first.end > first.start else { throw Check.invalidTiming }
            let duration = try Movie(source).duration
            if duration >= 60 {
                guard let segments = session.project?.segments, segments.count >= Int(duration / 19),
                      let last = segments.last, last.end >= duration - 1,
                      zip(segments, segments.dropFirst()).allSatisfy({ pair in pair.0.end <= pair.1.start }) else { throw Check.coverage }
                try record("long recognition segments=\(segments.count) endSeconds=\(Int(last.end))")
            }
            try record("edit and reopen")
            let edit = "Hello, Mimosa! 你好"
            session.edit(0, edit)
            guard session.message.isEmpty, session.project?.segments.first?.text == edit, first.original != edit else { throw Check.editLost }
            let reopened = Session()
            guard reopened.project?.segments.first?.text == edit,
                  reopened.project?.segments.first?.original == first.original, reopened.project?.revision == 1,
                  reopened.ready else { throw Check.projectLost }
            try record("reject unreadable video without losing project")
            await session.importVideo(invalid)
            guard !session.message.isEmpty, session.project?.segments.first?.text == edit,
                  Session().project?.segments.first?.text == edit else { throw Check.failedRecovery }
            try record("export")
            await session.export()
            guard session.message.isEmpty, let file = session.saved else { throw Check.missingExport }
            guard file.bytes > 0, file.bytes < 100_000_000 else { throw Check.exportSize }
            try record("full audio and video decode")
            guard let edited = reopened.project?.segments.first else { throw Check.projectLost }
            let decoded = try await Task.detached { try decode(file, source: source, edited: edited) }.value
            try fm.copyItem(at: file, to: documents.appendingPathComponent("result.mp4"))
            session.edit(0, "Second revision")
            guard session.saved == nil, session.project?.revision == 2 else { throw Check.staleExport }
            try record("PASS frames=\(decoded.frames) audioSamples=\(decoded.audioSamples) bytes=\(file.bytes)")
        } catch {
            let reason = (error as? Check)?.rawValue ?? (error as? TransferSmoke.Check).map { String(describing: $0) } ?? "errorCode=\((error as NSError).code)"
            try? record("FAIL: \(stage) (\(reason))")
        }
    }
}
#endif
