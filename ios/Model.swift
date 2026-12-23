import CryptoKit
import Foundation

enum Failure: Error { case archive, transfer, media, speech, size }
typealias ProgressHandler = @Sendable (Double) -> Void
let fm = FileManager.default

extension URL {
    // URL resource values may be cached across retries while the same file grows.
    var bytes: Int { (try? fm.attributesOfItem(atPath: path)[.size] as? NSNumber)?.intValue ?? 0 }
}

struct Model: Decodable {
    struct Entry: Decodable { let file: String; let bytes: Int; let sha256: String }
    let source: URL
    let files: [Entry]
    let bytes: Int
    static let official = try! JSONDecoder().decode(Model.self, from: Data(contentsOf:
        Bundle.main.url(forResource: "model-manifest", withExtension: "json")!))
    var name: String { source.deletingPathExtension().deletingPathExtension().lastPathComponent }
    func ready(_ folder: URL) -> Bool {
        files.allSatisfy { folder.appendingPathComponent($0.file).bytes == $0.bytes }
    }

    func install(_ archive: URL, in root: URL, progress: ProgressHandler) throws {
        let staging = root.appendingPathComponent(name + ".import")
        let destination = root.appendingPathComponent(name)
        try? fm.removeItem(at: staging)
        defer { try? fm.removeItem(at: staging) }
        try fm.createDirectory(at: staging.appendingPathComponent("tokenizer"), withIntermediateDirectories: true)
        guard let stream = BZ2_bzopen(archive.path, "rb") else { throw Failure.archive }
        defer { BZ2_bzclose(stream) }
        func read(_ size: Int) throws -> Data {
            try Task.checkCancellation()
            var data = Data(count: size)
            let count = data.withUnsafeMutableBytes { BZ2_bzread(stream, $0.baseAddress, Int32(size)) }
            guard count == size else { throw Failure.archive }
            return data
        }
        var remaining = files, installed = 0, budget = bytes + 64 * 1024 * 1024
        while true {
            let header = try read(512)
            if header.allSatisfy({ $0 == 0 }) {
                guard remaining.isEmpty else { throw Failure.archive }
                break
            }
            func field(_ range: Range<Int>) -> String {
                String(decoding: header[range].prefix(while: { $0 != 0 }), as: UTF8.self)
            }
            let prefix = field(257..<263) == "ustar" ? field(345..<500) : ""
            let path = (prefix.isEmpty ? "" : prefix + "/") + field(0..<100)
            let parts = path.split(separator: "/").filter { $0 != "." }
            let checksum = header.enumerated().reduce(0) { $0 + ((148..<156).contains($1.offset) ? 32 : Int($1.element)) }
            guard !path.hasPrefix("/"), !path.contains("\\"), !parts.contains(".."),
                  checksum == Int(field(148..<156).trimmingCharacters(in: .whitespaces), radix: 8),
                  let size = Int(field(124..<136).trimmingCharacters(in: .whitespaces), radix: 8),
                  size >= 0, size <= budget else { throw Failure.archive }
            budget -= size + 512
            let key = parts.dropFirst().joined(separator: "/")
            var output: FileHandle?, hash = SHA256()
            if files.contains(where: { $0.file == key }) {
                guard let index = remaining.firstIndex(where: { $0.file == key }),
                      header[156] == 48 || header[156] == 0, remaining[index].bytes == size else { throw Failure.archive }
                let target = staging.appendingPathComponent(remaining[index].file)
                try Data().write(to: target)
                output = try FileHandle(forWritingTo: target)
            }
            var left = size
            while left > 0 {
                let block = try read(min(left, 256 * 1024))
                if let output {
                    try output.write(contentsOf: block)
                    hash.update(data: block)
                    installed += block.count
                    progress(Double(installed) / Double(bytes))
                }
                left -= block.count
            }
            if let output {
                try output.close()
                let digest = hash.finalize().map { String(format: "%02x", $0) }.joined()
                guard let index = remaining.firstIndex(where: { $0.file == key }),
                      remaining[index].sha256 == digest else { throw Failure.archive }
                remaining.remove(at: index)
            }
            if size % 512 != 0 { _ = try read(512 - size % 512) }
        }
        try Task.checkCancellation()
        if fm.fileExists(atPath: destination.path) { try fm.removeItem(at: destination) }
        try fm.moveItem(at: staging, to: destination)
    }
}

// A serial session delegate streams the archive into private storage; no opaque resume data.
final class Transfer: NSObject, URLSessionDataDelegate, @unchecked Sendable {
    static let archiveBytes = 878_702_423
    private let total: Int
    private let configuration: URLSessionConfiguration
    private let source: URL
    private let file: URL
    private let progress: ProgressHandler
    private var handle: FileHandle?
    private var count: Int
    private var error: Error?
    private let startLock = NSLock()
    private var started = false
    private var completion: CheckedContinuation<Void, Error>?

    private init(file: URL, total: Int, configuration: URLSessionConfiguration, source: URL, progress: @escaping ProgressHandler) {
        self.file = file
        self.total = total
        self.configuration = configuration
        self.source = source
        self.progress = progress
        count = file.bytes
    }

    static func download(file: URL, total: Int = archiveBytes, configuration: URLSessionConfiguration = .ephemeral,
                         source: URL = Model.official.source, progress: @escaping ProgressHandler) async throws {
        for attempt in 0...1 {
            try Task.checkCancellation()
            let transfer = Transfer(file: file, total: total, configuration: configuration, source: source, progress: progress)
            do { try await transfer.run(); return }
            catch TransferError.invalidRange where attempt == 0 {
                if fm.fileExists(atPath: file.path) { try fm.removeItem(at: file) }
            }
        }
    }

    private enum TransferError: Error { case invalidRange }

    private func run() async throws {
        if count > total { try fm.removeItem(at: file); count = 0 }
        if count == total { return }
        let session = URLSession(configuration: configuration, delegate: self, delegateQueue: nil)
        defer { session.invalidateAndCancel() }
        var request = URLRequest(url: source)
        if count > 0 { request.setValue("bytes=\(count)-", forHTTPHeaderField: "Range") }
        let task = session.dataTask(with: request)
        try await withTaskCancellationHandler(operation: {
            try await withCheckedThrowingContinuation { continuation in
                startLock.withLock {
                    completion = continuation
                    started = true
                    task.resume()
                    if Task.isCancelled { task.cancel() }
                }
            }
        }, onCancel: {
            self.startLock.withLock { if self.started { task.cancel() } }
        })
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, willPerformHTTPRedirection response: HTTPURLResponse,
                    newRequest request: URLRequest, completionHandler: @escaping (URLRequest?) -> Void) {
        guard let host = request.url?.host, request.url?.scheme == "https",
              host == "github.com" || host.hasSuffix(".githubusercontent.com") else { return completionHandler(nil) }
        var next = request
        if count > 0 { next.setValue("bytes=\(count)-", forHTTPHeaderField: "Range") }
        completionHandler(next)
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive response: URLResponse,
                    completionHandler: @escaping (URLSession.ResponseDisposition) -> Void) {
        do {
            guard let http = response as? HTTPURLResponse else { throw Failure.transfer }
            switch http.statusCode {
            case 200:
                guard response.expectedContentLength < 0 || response.expectedContentLength == total else { throw Failure.transfer }
                try Data().write(to: file)
                count = 0
            case 206:
                guard count > 0,
                      http.value(forHTTPHeaderField: "Content-Range") == "bytes \(count)-\(total - 1)/\(total)",
                      response.expectedContentLength < 0 || response.expectedContentLength == total - count else {
                    throw TransferError.invalidRange
                }
            case 416: throw TransferError.invalidRange
            default: throw Failure.transfer
            }
            handle = try FileHandle(forWritingTo: file)
            try handle?.seekToEnd()
            completionHandler(.allow)
        } catch { self.error = error; completionHandler(.cancel) }
    }

    func urlSession(_ session: URLSession, dataTask: URLSessionDataTask, didReceive data: Data) {
        do {
            guard count + data.count <= total, let handle else { throw Failure.transfer }
            try handle.write(contentsOf: data)
            count += data.count
            progress(Double(count) / Double(total))
        } catch { self.error = error; dataTask.cancel() }
    }

    func urlSession(_ session: URLSession, task: URLSessionTask, didCompleteWithError failure: Error?) {
        do {
            try handle?.close()
            if let cause = error ?? failure { throw cause }
            guard count == total else { throw Failure.transfer }
            completion?.resume()
        } catch { completion?.resume(throwing: error) }
    }
}
