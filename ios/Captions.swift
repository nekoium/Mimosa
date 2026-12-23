import UIKit
import AVFoundation

struct Project: Codable {
    let source: String
    var segments: [Segment] = []
    var revision = 0
    func video(in root: URL) -> URL { root.appendingPathComponent((source as NSString).lastPathComponent) }
    func save(in root: URL) throws {
        try JSONEncoder().encode(self).write(to: root.appendingPathComponent("project.json"), options: .atomic)
    }
}

struct Segment: Codable {
    let start, end: Double
    let original: String
    var text: String
}

struct Cue {
    let start, end: Double
    let lines: [String]
}

struct Captions {
    let size: CGSize
    let font: UIFont
    let cues: [Cue]

    init(_ segments: [Segment], size: CGSize) {
        self.size = size
        // Leave room for both lines even on wide landscape footage.
        let font = UIFont.systemFont(ofSize: min(size.width / 12, size.height * 0.09))
        self.font = font
        let width = size.width * 740 / 1080
        self.cues = segments.flatMap { segment -> [Cue] in
            func fits(_ string: String) -> Bool { string.size(withAttributes: [.font: font]).width <= width }
            var groups = [[String]](), lines = [String](), line = ""
            func finishLine() {
                let trimmed = line.trimmingCharacters(in: .whitespacesAndNewlines)
                if !trimmed.isEmpty { lines.append(trimmed) }
                line = ""
                if lines.count == 2 { groups.append(lines); lines = [] }
            }
            func finishCue() {
                finishLine()
                if !lines.isEmpty { groups.append(lines); lines = [] }
            }
            for match in segment.text.matches(of: /[A-Za-z0-9]+(?:[.:\/_'’-][A-Za-z0-9]+)*|\s+|./) {
                let word = String(match.output)
                if !fits(line + word) { finishLine() }
                for char in word {
                    if !fits(line + String(char)) { finishLine() }
                    if !line.isEmpty || !char.isWhitespace { line.append(char) }
                }
                let length = lines.joined().utf16.count + line.utf16.count
                if length >= 4 && "。！？.!?；;".contains(word) || length >= 12 && "，,".contains(word) { finishCue() }
            }
            finishCue()
            let total = Double(groups.flatMap { $0 }.joined().utf16.count)
            var offset = 0.0
            func time() -> Double { segment.start + (segment.end - segment.start) * offset / total }
            return groups.map { lines in
                let start = time()
                offset += Double(lines.joined().utf16.count)
                return Cue(start: start, end: time(), lines: lines)
            }
        }
    }

    func image(_ cue: Cue) -> UIImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        return UIGraphicsImageRenderer(size: size, format: format).image { context in
            context.cgContext.setLineJoin(.round)
            let style = NSMutableParagraphStyle()
            style.alignment = .center
            for (index, line) in cue.lines.enumerated() {
                let top = size.height * 1450 / 1920 + CGFloat(index) * font.pointSize * 1.2
                // Paint the fill last so the outline cannot cover thin white glyphs.
                let rect = CGRect(x: 0, y: top, width: size.width, height: font.lineHeight + 2)
                line.draw(in: rect, withAttributes: [.font: font, .strokeColor: UIColor.black,
                                                     .strokeWidth: 8, .paragraphStyle: style])
                line.draw(in: rect, withAttributes: [.font: font, .foregroundColor: UIColor.white, .paragraphStyle: style])
            }
        }
    }
}
