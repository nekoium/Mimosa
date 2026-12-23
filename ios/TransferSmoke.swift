#if SMOKE && targetEnvironment(simulator)
import Foundation

// A private per-session protocol, never registered globally. No listener or live server.
private final class FixtureProtocol: URLProtocol {
    static let prefixSize = 262_144
    static let payload = Data(repeating: 0x3a, count: 1_048_576)
    override class func canInit(with request: URLRequest) -> Bool { true }
    override class func canonicalRequest(for request: URLRequest) -> URLRequest { request }
    private var disconnect: Timer?
    override func stopLoading() { disconnect?.invalidate() }
    override func startLoading() {
        let url = request.url!, mode = url.lastPathComponent
        let range = request.value(forHTTPHeaderField: "Range")
        let offset = Self.prefixSize, total = Self.payload.count
        let resumed = range == "bytes=\(offset)-"
        var status = 200, headers = ["Content-Length": String(total)], data = Self.payload
        if mode == "unavailable" { status = 503 }
        if mode == "mustResume" && !resumed { status = 400 }
        if range != nil && mode != "ignore" && mode != "unavailable" {
            status = resumed ? 206 : 400
            data = data.dropFirst(offset)
            headers = ["Content-Length": String(total - offset), "Content-Range": "bytes \(offset)-\(total-1)/\(total)"]
            if mode == "range" { headers["Content-Range"] = "bytes \(offset-1)-\(total-1)/\(total)" }
            if mode == "length" { headers["Content-Length"] = String(total - offset + 1) }
            if mode == "unsatisfied" { status = 416 }
        }
        let response = HTTPURLResponse(url: url, statusCode: status, httpVersion: "HTTP/1.1", headerFields: headers)!
        client?.urlProtocol(self, didReceive: response, cacheStoragePolicy: .notAllowed)
        if mode == "pause" || mode == "disconnect" {
            client?.urlProtocol(self, didLoad: data.prefix(offset))
            if mode == "disconnect" {
                // Let the session consume the first chunk before injecting a transport error.
                disconnect = Timer.scheduledTimer(withTimeInterval: 0.25, repeats: false) { [weak self] _ in
                    guard let self else { return }
                    self.client?.urlProtocol(self, didFailWithError: URLError(.networkConnectionLost))
                }
            }
            return
        }
        client?.urlProtocol(self, didLoad: data)
        client?.urlProtocolDidFinishLoading(self)
    }
}

enum TransferSmoke {
    enum Check: Error { case acceptedFailure, prefix, content, cancellation(Int, Int) }

    static func run(in root: URL) async throws {
        let file = root.appendingPathComponent("fixture.part")
        defer { try? fm.removeItem(at: file) }
        let payload = FixtureProtocol.payload, offset = FixtureProtocol.prefixSize
        @Sendable func download(_ name: String) async throws {
            let config = URLSessionConfiguration.ephemeral
            config.protocolClasses = [FixtureProtocol.self]
            try await Transfer.download(file: file, total: payload.count, configuration: config,
                source: URL(string: "https://fixture.invalid/\(name)")!, progress: { _ in })
        }
        let paused = Task { try await download("pause") }
        for _ in 0..<200 where file.bytes != offset { try await Task.sleep(nanoseconds: 10_000_000) }
        paused.cancel()
        let result = await paused.result
        if case .success = result { throw Check.cancellation(file.bytes, 0) }
        if case .failure(let cause) = result, (try? Data(contentsOf: file)) != payload.prefix(offset) {
            throw Check.cancellation(file.bytes, (cause as NSError).code)
        }
        try await download("mustResume")
        guard try Data(contentsOf: file) == payload else { throw Check.content }
        // A finished prefix must not need a network response, even when offline.
        try await download("unavailable")
        try fm.removeItem(at: file)
        for fault in ["disconnect", "unavailable"] {
            do { try await download(fault); throw Check.acceptedFailure }
            catch let error as Check { throw error }
            catch { guard (try? Data(contentsOf: file)) == payload.prefix(offset) else { throw Check.prefix } }
        }
        try await download("mustResume")
        guard try Data(contentsOf: file) == payload else { throw Check.content }
        for fault in ["ignore", "range", "length", "unsatisfied", "oversized"] {
            try Data(repeating: 0, count: fault == "oversized" ? payload.count + 1 : offset).write(to: file)
            try await download(fault)
            guard try Data(contentsOf: file) == payload else { throw Check.content }
        }
    }
}
#endif
