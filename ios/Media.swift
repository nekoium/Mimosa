import AVFoundation
import CoreImage

struct Movie {
    let asset: AVURLAsset
    let video, audio: AVAssetTrack
    let size: CGSize
    let transform: CGAffineTransform
    let duration: Double

    init(_ url: URL) throws {
        let asset = AVURLAsset(url: url)
        guard let video = asset.tracks(withMediaType: .video).first,
              let audio = asset.tracks(withMediaType: .audio).first,
              asset.duration.seconds.isFinite, asset.duration.seconds > 0 else { throw Failure.media }
        self.asset = asset
        self.video = video
        self.audio = audio
        duration = asset.duration.seconds
        let rect = CGRect(origin: .zero, size: video.naturalSize).applying(video.preferredTransform).standardized
        guard rect.width >= 2, rect.height >= 2 else { throw Failure.media }
        let scale = min(1, 720 / min(rect.width, rect.height))
        size = CGSize(width: floor(rect.width * scale / 2) * 2, height: floor(rect.height * scale / 2) * 2)
        // AV track transforms use a top-left origin; Core Image uses bottom-left.
        transform = CGAffineTransform(scaleX: 1, y: -1)
            .concatenating(video.preferredTransform)
            .concatenating(CGAffineTransform(scaleX: size.width / rect.width, y: -size.height / rect.height))
    }

    func pcm(_ reader: AVAssetReader, rate: Int, channels: Int) throws -> AVAssetReaderAudioMixOutput {
        let output = AVAssetReaderAudioMixOutput(audioTracks: [audio], audioSettings: [
            AVFormatIDKey: kAudioFormatLinearPCM, AVSampleRateKey: rate, AVNumberOfChannelsKey: channels,
            AVLinearPCMBitDepthKey: 32, AVLinearPCMIsFloatKey: true, AVLinearPCMIsNonInterleaved: false,
            AVLinearPCMIsBigEndianKey: false
        ])
        guard reader.canAdd(output) else { throw Failure.media }
        reader.add(output)
        return output
    }

    static func samples(_ buffer: CMSampleBuffer) throws -> UnsafeMutableBufferPointer<Float> {
        guard let block = CMSampleBufferGetDataBuffer(buffer) else { throw Failure.media }
        var pointer: UnsafeMutablePointer<Int8>?, length = 0, total = 0
        guard CMBlockBufferGetDataPointer(block, atOffset: 0, lengthAtOffsetOut: &length,
                totalLengthOut: &total, dataPointerOut: &pointer) == noErr, length == total, let pointer else { throw Failure.media }
        return UnsafeMutableBufferPointer(start: UnsafeMutableRawPointer(pointer).assumingMemoryBound(to: Float.self), count: total / 4)
    }

    static func cut(_ samples: [Float]) -> Int {
        guard samples.count >= 19 * 16000 else { return samples.count }
        var quietest = Float.infinity, end = 18 * 16000
        for candidate in stride(from: 10 * 16000, to: 18 * 16000, by: 1600) {
            let energy = samples[candidate..<(candidate + 1600)].reduce(Float.zero) { $0 + $1 * $1 }
            if energy < quietest { quietest = energy; end = candidate + 800 }
        }
        return end
    }

    func transcribe(model: URL, progress: ProgressHandler) throws -> [Segment] {
        let reader = try AVAssetReader(asset: asset)
        let output = try pcm(reader, rate: 16000, channels: 1)
        guard let recognizer = loadRecognizer(model.path) else { throw Failure.speech }
        defer { releaseRecognizer(recognizer) }
        guard reader.startReading() else { throw Failure.media }
        var pending = [Float](), segments = [Segment](), offset: Double?
        repeat {
            while pending.count < 19 * 16000, let buffer = output.copyNextSampleBuffer() {
                if offset == nil { offset = buffer.presentationTimeStamp.seconds }
                try withExtendedLifetime(buffer) { pending.append(contentsOf: try Self.samples(buffer)) }
            }
            guard reader.status != .failed, let start = offset else { throw Failure.media }
            if pending.isEmpty { break }
            let count = Self.cut(pending)
            let end = start + Double(count) / 16000
            guard let result = pending.withUnsafeBufferPointer({ recognize(recognizer, $0.baseAddress, Int32(count)) }) else { throw Failure.speech }
            let text = String(cString: result).trimmingCharacters(in: .whitespacesAndNewlines)
            free(result)
            if !text.isEmpty { segments.append(Segment(start: start, end: end, original: text, text: text)) }
            pending.removeFirst(count)
            offset = end
            progress(min(end / duration, 1))
        } while !pending.isEmpty || reader.status == .reading
        guard !segments.isEmpty else { throw Failure.speech }
        return segments
    }

    func export(_ segments: [Segment], to url: URL, progress: ProgressHandler) async throws {
        for retry in [false, true] {
            let budget = 800_000_000 * (retry ? 0.72 : 0.88) / duration
            guard budget > 160_000 else { throw Failure.size }
            let rate = Int(min(retry ? 1_500_000 : 2_000_000, budget - 128_000))
            do {
                try await encode(segments, to: url, rate: rate, progress: progress)
                if url.bytes > 0 && url.bytes < 100_000_000 { return }
                try fm.removeItem(at: url)
            } catch { try? fm.removeItem(at: url); throw error }
        }
        throw Failure.size
    }

    private func encode(_ segments: [Segment], to url: URL, rate: Int, progress: ProgressHandler) async throws {
        let reader = try AVAssetReader(asset: asset)
        let sound = try pcm(reader, rate: 44100, channels: 2)
        let pixels = [kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA]
        let frames = AVAssetReaderTrackOutput(track: video, outputSettings: pixels)
        guard reader.canAdd(frames) else { throw Failure.media }
        reader.add(frames)
        let writer = try AVAssetWriter(outputURL: url, fileType: .mp4)
        let picture = AVAssetWriterInput(mediaType: .video, outputSettings: [
            AVVideoCodecKey: AVVideoCodecType.h264, AVVideoWidthKey: Int(size.width), AVVideoHeightKey: Int(size.height),
            AVVideoCompressionPropertiesKey: [AVVideoAverageBitRateKey: rate]
        ])
        let adaptor = AVAssetWriterInputPixelBufferAdaptor(assetWriterInput: picture, sourcePixelBufferAttributes: [
            kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA,
            kCVPixelBufferWidthKey as String: Int(size.width), kCVPixelBufferHeightKey as String: Int(size.height)
        ])
        let voice = AVAssetWriterInput(mediaType: .audio, outputSettings: [
            AVFormatIDKey: kAudioFormatMPEG4AAC, AVSampleRateKey: 44100, AVNumberOfChannelsKey: 2, AVEncoderBitRateKey: 128000
        ])
        guard writer.canAdd(picture), writer.canAdd(voice) else { throw Failure.media }
        writer.add(picture)
        writer.add(voice)
        guard reader.startReading(), writer.startWriting() else { throw Failure.media }
        defer {
            if writer.status == .writing { writer.cancelWriting() }
            if reader.status == .reading { reader.cancelReading() }
        }
        writer.startSession(atSourceTime: .zero)
        let captions = Captions(segments, size: size)
        let context = CIContext(options: [.cacheIntermediates: false])
        var cached: (index: Int, overlay: CIImage)?
        var videoDone = false, audioDone = false
        while !videoDone || !audioDone {
            try Task.checkCancellation()
            guard writer.status == .writing, reader.status != .failed else { throw Failure.media }
            var advanced = false
            if !videoDone && picture.isReadyForMoreMediaData {
                advanced = true
                try autoreleasepool {
                    guard let sample = frames.copyNextSampleBuffer() else {
                        picture.markAsFinished(); videoDone = true; return
                    }
                    var output: CVPixelBuffer?
                    guard let input = sample.imageBuffer, let pool = adaptor.pixelBufferPool,
                          CVPixelBufferPoolCreatePixelBuffer(nil, pool, &output) == kCVReturnSuccess,
                          let output else { throw Failure.media }
                    let time = sample.presentationTimeStamp
                    var image = CIImage(cvPixelBuffer: input).transformed(by: transform)
                    image = image.transformed(by: CGAffineTransform(translationX: -image.extent.minX, y: -image.extent.minY))
                    if let index = captions.cues.firstIndex(where: { $0.start <= time.seconds && time.seconds < $0.end }) {
                        if cached?.index != index {
                            guard let overlay = CIImage(image: captions.image(captions.cues[index])) else { throw Failure.media }
                            cached = (index, overlay)
                        }
                        if let cached { image = cached.overlay.composited(over: image) }
                    }
                    context.render(image, to: output)
                    guard adaptor.append(output, withPresentationTime: time) else { throw Failure.media }
                    progress(time.seconds / duration)
                }
            }
            if !audioDone && voice.isReadyForMoreMediaData {
                advanced = true
                if let sample = sound.copyNextSampleBuffer() {
                    let floats = try Self.samples(sample)
                    for i in floats.indices { floats[i] = min(1, max(-1, floats[i] * 1.5)) }
                    guard voice.append(sample) else { throw Failure.media }
                } else { voice.markAsFinished(); audioDone = true }
            }
            if !advanced { try await Task.sleep(nanoseconds: 2_000_000) }
        }
        guard reader.status == .completed else { throw Failure.media }
        await writer.finishWriting()
        guard writer.status == .completed else { throw Failure.media }
    }
}
