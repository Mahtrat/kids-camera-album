# Kids Camera Album

An Android tablet app that shows the photos from a child's digital camera as an old-fashioned paper photo album. No folders, no import, no menus: connect the camera, the album opens, and you turn the pages with a finger.

![Turning a page](docs/images/page-turn.gif)

It was made for a Kodak Charmera keychain camera and an older Lenovo tablet. It should work with any camera or memory card that Android shows as a USB drive or SD card and that stores JPEG photos.

| Closed album | A photo in your hand |
|---|---|
| ![Album cover](docs/images/cover.jpg) | ![One photo on the table](docs/images/photo-in-hand.jpg) |

## How to use it

| To do this | Do this |
|---|---|
| Open the album | Connect the camera or insert its memory card, then open the app |
| Turn a page | Swipe, or tap an empty part of the page |
| Take a photo out of the album | Tap it |
| Look closer | Pinch to zoom, turn it with two fingers |
| Put it back | Swipe down, tap the table, or press Back |
| Delete it | Tap the red ✕ on the photo, then confirm |

The newest photos come first. When the camera is disconnected, the album closes and asks for the camera.

**Deleting is permanent.** The photo is removed from the memory card and there is no trash. The ✕ appears only on a photo that has been taken out of the album, and the app always asks first.

![Delete confirmation](docs/images/delete.jpg)

## Install

1. Download the APK from the [latest release](https://github.com/Mahtrat/kids-camera-album/releases/latest) on the tablet.
2. Open it and allow installation from this source when Android asks.

The app appears as **Valokuva-albumi**.

## First-time setup (for an adult)

1. Connect the camera or insert the memory card.
2. Open the app and tap **Valitse kamera** (Choose camera).
3. In the Android file picker, open the ☰ menu, choose the camera or card, open its photo folder (such as `DCIM` or `PHOTO`), and allow access.

Android remembers the choice. You need to choose again only if the card is formatted or replaced, or if you want to use another folder. To do that, press and hold the button on the "Kytke kamera" (Connect camera) screen.

Format the memory card as **FAT32**, because some tablets cannot read exFAT.

## How it works

- **Reading photos:** The app uses Android's folder picker (Storage Access Framework), so the same code handles a USB cable and a card slot. It checks every two seconds whether the chosen folder is available.
- **Privacy:** It has no internet permission, no ads and no tracking. Photos stay on the card and are not copied to the tablet.
- **Page turning:** The page is a bitmap drawn on a small bent mesh (`drawBitmapMesh`), without a 3D library. The grabbed corner leads, the back of the page shows its own photos, and the shadow follows the edge.
- **Slow tablets:** Pages are composed on a low-priority background thread before they are needed. During a turn the app only moves finished bitmaps. The animation follows the clock, so a slow device drops frames instead of slowing down.

The code is plain Kotlin with no runtime libraries beyond the Kotlin standard library.

| File | Purpose |
|---|---|
| `MainActivity.kt` | Watches the camera, folder choice, messages, delete confirmation |
| `Kamera.kt` | Reads and deletes photos in the chosen folder |
| `AlbumiView.kt` | Touch, animation and page cache |
| `Piirrin.kt` | Draws the table, cover, pages and paper photos |
| `Taite.kt` | Shape of the bending page |
| `Sivut.kt` | Sorting and page rules |

## Build

You need JDK 17 and the Android SDK (platform 35).

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

The app is then at `app/build/outputs/apk/debug/app-debug.apk`. Install it with `adb install -r <file>`.

## Limitations

- The app's texts and the code comments are in Finnish.
- It needs Android 5.0 or newer. It has been tested on an Android 15 emulator and run on an Android 10 tablet. Other versions are untested.
- Only JPEG photos are shown, not videos or RAW files. EXIF rotation is ignored.
- Cameras that connect only in PTP/MTP mode may not appear. Use the memory card instead.

This is a hobby project and is not affiliated with Kodak or Lenovo.

## License

[MIT](LICENSE)
