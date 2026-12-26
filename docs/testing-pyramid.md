# The Testing Pyramid 🔺

An update must never break what worked, and must never lose anything that people made. This page says which test does what, and how to work with them. [ADR 0014](adr/0014-testing-pyramid.md) says why it is built like this.

## The levels

From many quick tests at the bottom to a few slow ones at the top:

| Level | Where | Catches | Cannot catch | Runs in |
| --- | --- | --- | --- | --- |
| 1. Shared brain | `shared/src/commonTest` | Wrong maths, placement, texts and decisions, on the JVM and in JavaScript | Anything about a screen or a browser | `android-ci` |
| 2. Frozen data | `SavedSceneSamples`, `SavedRecordingSamplesTest`, `web/tests/e2e/savedDataSamples.ts` | Data written by an old version that no longer opens | Data in a form nobody froze | `android-ci`, `web-ci` |
| 3. Replayed motion | `app/src/test`, traces in `app/src/test/resources/traces` | Jumps and lag with real movement | Faults in the camera's picture | `android-ci` |
| 4. Shell units | `app/src/test`, `web/tests/unit` | Wrong files, buffers and browser plumbing | How the parts work together | `android-ci`, `web-ci` |
| 5. Whole web app | `web/tests/e2e` | Broken taps, sheets, recordings, offline use, in Chromium and in Safari's engine | Real phones | `web-ci` |
| 6. Pictures | `phone-pictures.spec.ts`, `iphone-pictures.spec.ts` | Something that looks different by accident | A picture that was approved by mistake | `web-ci` |
| 7. Whole Android app | `phonetest` | An app that does not install, start, ask for the camera or keep a scene | ARCore: the emulator has none | `android-ci` |
| 8. Update | `update.spec.ts`, `AppOnAPhoneTest` | Anything lost, or an old version that stays, when going from the version people have to the new one | Skipping several versions; level 2 covers the data for that | `web-ci`, `android-ci` |
| 9. Live site | `web/tests/live` | A release that did not arrive or does not work at its real address | Anything before the release | After `deploy-pages` |

**No test here proves that tracking is right on a real iPhone or Pixel.** A person with a phone has to check that. When something is wrong, [ask for a recording](field-capture-and-releases.md#5-recording-a-problem-in-the-web-app) and [turn it into a test](field-capture-and-releases.md#4-replaying-captured-traces-in-ci).

## Where a new test belongs

- **Repairing a fault:** first write a test that fails because of it, at the lowest level that can show it. Then repair it.
- **Something new:** put its decisions in `shared` and test them there. Add one browser or emulator test for the path a person takes, not one for each case.
- **Something the app stores:** add it to the update test and to the frozen data in the same pull request.
- **A new main screen:** add one picture.
- **A flaky test** is a fault. Find the cause. Never add a retry, and never make a test looser to get it green.

## The update test

`web-ci` builds two sites: the one from before the change, and the new one. For a pull request, "before" is the tip of the branch it merges into. For a push to `main`, it is the commit that `main` was at.

`update.spec.ts` opens the old site and uses it like a person would: a scene with its spot and objects, a 360 picture, the lens matched by hand, the install card dismissed, and a recording. Then the new site appears at the same address. The test opens the app again, sees the new version take over, and checks that everything is there and works, also without internet. A second test checks that the new version itself makes way for a later one, so nobody gets stuck on it.

- It looks only at what a person sees. Storage may change underneath.
- The steps on the old site use the page of the **old** version. If you rename a button that they tap, let the helper accept both names until the new version is released: `page.locator('#old').or(page.locator('#new'))`.

`AppOnAPhoneTest` does the same for Android: it installs the old APK, makes a scene, installs the new APK over it and opens the scene.

To run the web test yourself, put a built copy of the old site in `web/sites/before` and the new one in `web/dist`, then run `npm run test:update`.

## Changing stored data on purpose

A new way to store things is fine, if the new version still reads the old way.

1. **Teach the reader first.** Reading must accept the old form and the new one. In IndexedDB, raise the version in `localDatabase.ts` and convert the old stores in `onupgradeneeded`. Today it always opens version 1 and only knows how to create, so the first change has to add this.
2. **Freeze the new form.** Add a sample next to the old ones: in `SavedSceneSamples` (and point `NEWEST` at it), `SavedRecordingSamplesTest` or `savedDataSamples.ts`. `theSceneFileIsStillWrittenTheSameWay` and `recordingsAreStillKeptTheSameWay` fail when a form changes, to remind you.
3. **Never edit or delete an old sample.** Somebody still has that data on their phone.
4. **Leave the update test alone.** It must pass as it is.
5. **Think of the way back.** A new form that an older version cannot read makes it risky to return to that version. If you can, release the reader first and the writer later.
6. Samples use made-up places only, such as 52.34567, -4.76543. Never a real one.

## Approving pictures

`web/tests/approved-pictures` holds how the main screens should look, one folder for each kind of phone. CI compares every run with them. The camera and the pop-ups are hidden, because they change by themselves (`held-still.css`).

Only CI can make the pictures, because fonts and drawing differ on every computer. When a screen differs, or has no approved picture yet, `web-ci` fails and hands over what it saw:

1. Open the run and look at the artifact `new-pictures`. `web-playwright-pictures` holds the approved picture, the new one and the difference (`-expected`, `-actual`, `-diff`).
2. **Look at every picture.** If the change is an accident, repair the app.
3. If it is what you wanted, run `tools/approve_pictures.sh <run id>`, look again at what `git status` lists, and commit it.

Good to know:

- Only 40 points of a picture may differ. It was 0.2 % of the picture at first, and then a whole new button slipped through. A tiny change can still do that, so test numbers and texts in another level.
- The job runs on a fixed version of Ubuntu. Moving to a newer one, or to a new Playwright, can change the fonts. Then approve all pictures again in that pull request, and change nothing else in it.
- The light in a scene with a saved spot follows the sun, so a picture of one needs a fixed date and time: `pretendItIs` in `phone.ts`.
- Two pull requests that change the same screen each approve their own picture. The second one to merge has to approve again.

## When the live site fails

`live-site` runs after each release. It waits up to 12 minutes for GitHub Pages to show the new commit. Then it opens the site, looks for every offline file, places an object and uses the app without internet. Everything it makes stays in its own browser.

If it fails:

1. Read which step failed, and open the address yourself.
2. If the old commit is still there after 12 minutes, run the failed job again: GitHub was slow.
3. If the release is broken, revert the pull request with a new pull request. It goes through the same checks.

There is no automatic return to the version before. Phones that already have the new version may hold data that the old one cannot read, and the fault may be in GitHub Pages and not in the app.
