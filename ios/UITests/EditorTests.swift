import XCTest

// The wrapper installs only on a new, disposable iPhone simulator with synthetic data.
@MainActor final class EditorTests: XCTestCase {
    private let app = XCUIApplication(bundleIdentifier: "dev.nekoium.mimosa.smoke")
    override func setUp() async throws {
        continueAfterFailure = false
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()
        XCTAssertTrue(app.buttons["Change video"].waitForExistence(timeout: 20))
    }

    private func visible(_ label: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@ OR identifier == %@", label, label)).firstMatch
    }

    private func tap(_ label: String) -> Bool {
        let matches = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@ OR identifier == %@ OR label BEGINSWITH %@", label, label, label + ","))
        guard matches.firstMatch.waitForExistence(timeout: 2),
              let element = matches.allElementsBoundByIndex.first(where: { $0.isHittable }) else { return false }
        element.tap()
        return true
    }

    func testEditSeekOpenAndShare() {
        let timestamp = app.buttons["00:00"].firstMatch
        XCTAssertTrue(timestamp.waitForExistence(timeout: 5))
        timestamp.tap()
        let field = app.descendants(matching: .any).matching(identifier: "segment-0").firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 5))
        field.tap()
        field.typeText(" UI")
        app.buttons["Done"].firstMatch.tap()
        app.buttons["Export video"].tap()
        XCTAssertTrue(app.staticTexts["Video saved"].waitForExistence(timeout: 200))
        app.buttons["Open"].tap()
        let done = app.buttons["Done"].firstMatch
        XCTAssertTrue(done.waitForExistence(timeout: 10))
        done.tap()
        let share = app.buttons["Share"].firstMatch
        XCTAssertTrue(share.waitForExistence(timeout: 10))
        share.tap()
        // Only inspect and dismiss the system activity list. Do not invoke an external service or Copy.
        let save = visible("Save to Files")
        XCTAssertTrue(save.waitForExistence(timeout: 10) || visible("Copy").exists || app.otherElements["ActivityListView"].exists)
        if !tap("Close") && !tap("Cancel") { app.swipeDown() }
        XCTAssertTrue(app.buttons["Export video"].waitForExistence(timeout: 5))
    }

    func testFilesPicker() {
        app.buttons["Change video"].tap()
        let cancel = app.buttons["Cancel"].firstMatch
        XCTAssertTrue(cancel.waitForExistence(timeout: 10))
        cancel.tap()
        XCTAssertTrue(app.buttons["Change video"].waitForExistence(timeout: 5))
        app.buttons["Change video"].tap()
        XCTAssertTrue(cancel.waitForExistence(timeout: 10))
        if !tap("demo") && !tap("demo.mp4") {
            _ = tap("Browse")
            if !tap("demo") && !tap("demo.mp4") {
                if !tap("On My iPhone") { _ = tap("Browse"); XCTAssertTrue(tap("On My iPhone")) }
                _ = tap("Mimosa")
                XCTAssertTrue(tap("demo") || tap("demo.mp4"))
            }
        }
        let open = app.buttons["Open"].firstMatch
        if open.exists && open.isHittable { open.tap() }
        XCTAssertTrue(app.staticTexts["Transcribing…"].waitForExistence(timeout: 15))
        XCTAssertTrue(app.buttons["Export video"].waitForExistence(timeout: 160))
    }
}
