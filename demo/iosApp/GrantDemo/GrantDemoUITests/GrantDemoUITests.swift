import XCTest

/// Drives the demo through real iOS permission alerts. Each test resets the app's permissions
/// first, so the tests do not depend on each other. Written against an iOS 18 simulator.
final class GrantDemoUITests: XCTestCase {
    private let app = XCUIApplication()
    private let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")

    override func setUp() {
        continueAfterFailure = false
        for resource: XCUIProtectedResource in [.camera, .microphone, .contacts, .location, .photos] {
            app.resetAuthorizationStatus(for: resource)
        }
        app.launch()
        tap("Start Demo")
    }

    private func element(containing text: String) -> XCUIElement {
        app.descendants(matching: .any)
            .matching(NSPredicate(format: "label CONTAINS %@", text))
            .firstMatch
    }

    private func tap(_ text: String) {
        var target = element(containing: text)
        var swipes = 0
        while !(target.waitForExistence(timeout: 5) && target.isHittable) && swipes < 4 {
            app.swipeUp(velocity: .slow)
            sleep(1) // let Compose settle and republish the element frames
            swipes += 1
            target = element(containing: text)
        }
        XCTAssertTrue(target.exists, "not found: \(text)\n\(app.debugDescription)")
        // Compose republishes frames a moment after scrolling; tap only once the frame holds still.
        var frame = CGRect.null
        while frame != target.frame {
            frame = target.frame
            sleep(1)
        }
        target.tap()
    }

    private func answerAlert(_ titles: [String]) {
        let alert = springboard.alerts.firstMatch
        XCTAssertTrue(alert.waitForExistence(timeout: 15), "no system alert")
        for title in titles where alert.buttons[title].exists {
            alert.buttons[title].tap()
            return
        }
        XCTFail("none of \(titles) in \(alert.debugDescription)")
    }

    private func assertShown(_ text: String) {
        XCTAssertTrue(element(containing: text).waitForExistence(timeout: 15), app.debugDescription)
    }

    func testSequentialCameraThenMicrophone() {
        tap("Request Camera → Microphone")
        answerAlert(["Allow", "OK"])
        answerAlert(["Allow", "OK"])
        assertShown("Both grants granted")
    }

    func testLocationWithPreciseOffIsPartiallyGranted() {
        tap("Request Location + Storage")
        // The two prompts come in either order.
        for _ in 0..<2 {
            answerAlert(["Allow While Using App", "Allow Full Access", "Allow Access to All Photos"])
        }
        assertShown("All grants in group granted")

        let settings = XCUIApplication(bundleIdentifier: "com.apple.Preferences")
        settings.terminate()
        app.activate()
        XCUIApplication(bundleIdentifier: "com.apple.Preferences").launch()
        for row in ["Apps", "GrantDemo", "Location"] {
            let cell = settings.staticTexts[row].firstMatch
            var swipes = 0
            while !(cell.waitForExistence(timeout: 3) && cell.isHittable) && swipes < 8 {
                settings.swipeUp()
                swipes += 1
            }
            XCTAssertTrue(cell.exists, "no \(row) row\n\(settings.debugDescription)")
            cell.tap()
        }
        let precise = settings.switches["Precise Location"].firstMatch
        XCTAssertTrue(precise.waitForExistence(timeout: 5), settings.debugDescription)
        precise.coordinate(withNormalizedOffset: CGVector(dx: 0.92, dy: 0.5)).tap()
        sleep(1)
        XCTAssertEqual(precise.value as? String, "0")

        app.launch()
        tap("Start Demo")
        tap("Refresh Status")
        assertShown("Partial")
    }

    func testContactsDenialOffersSettings() {
        tap("Request Contacts (Test Denial)")
        answerAlert(["Don’t Allow", "Don't Allow"])
        tap("Request Contacts (Test Denial)")
        assertShown("Open Settings")
    }
}
