# jellyfin ride

Puts jellyfin inside the peloton ride screen, so you can watch your own stuff while the workout stats, timer, and all the other peloton controls stay on screen.

It adds a jellyfin tile to the entertainment page.
You tap it, it opens peloton's normal ride screen the same way the youtube tile does, then it lays jellyfin's web player over the spot where youtube would play.
The youtube tile still works like before.

![The jellyfin tile above the other entertainment tiles](docs/entertainment-tile.png)

## How it works

It's basically an accessibility service, same kind of thing screen readers use.
It reads what peloton has on screen, draws the jellyfin tile and player on top, and gets out of the way when peloton shows something.

- Popups like bluetooth, heart rate, and guidance cut a hole in the player and dim it the same way peloton does, so you can still use them.
- The player stretches into the empty space above and below the video area.
- The round button beside the player switches to a bigger theater mode that covers peloton's top bar but keeps the stats visible, you tap it again to get the top bar back.
- Holding that button down lets you change servers.

Nothing gets sent anywhere except your own jellyfin server.

## What you need

- A peloton bike or bike+ (tested on a bike running android 10, model TTR01).
- A jellyfin server the bike can reach.
- A computer and a usb cable for the install, the peloton can't install apps on its own.
- [android platform-tools](https://developer.android.com/tools/releases/platform-tools), which is where `adb` comes from.

## Install

### 1. Turn on usb debugging on the peloton

1. Tap **Settings** in the top right corner, then **Device Settings**, which opens the android settings.
2. Go to **System > About tablet** and tap **Build number** seven times, that turns on developer options.
3. Go back to **System > Developer options** and turn on **USB debugging**.
4. Plug the computer into the usb port on the back of the screen.
5. Tap **Allow** on the "Allow USB debugging?" prompt on the bike.

### 2. Run the installer

Download the zip from the [latest release](https://github.com/NC1107/jellyfin-ride/releases/latest) and unzip it.

On mac or linux:

```sh
./install.sh
```

On windows you can just double click `install.bat`.

The script installs the app, lets it see when the ride screen opens, and turns on the accessibility service.

### 3. Set it up on the bike

Open **Entertainment** and tap the jellyfin tile.
The first time it asks for your server address, which is whatever you type into a browser to open jellyfin, like `jellyfin.example.com` or `192.168.1.10:8096`.
After that you sign in on jellyfin's own login page like normal.

![The server setup screen inside the ride screen](docs/setup.png)

You can unplug the computer after this, it doesn't need it again.

## Updating

Download the new release and run the installer again, your server and login stay.

## Uninstalling

```sh
adb uninstall app.jellyfinride
```

## Troubleshooting

- **The installer keeps waiting for the peloton.** It's usually the cable, a lot of usb cables only charge, so try another one or a different port on the computer. If it says to tap allow, the prompt is on the bike's screen.
- **"More than one device is connected".** Unplug the other phone or tablet, or pick the bike with `ANDROID_SERIAL=<serial> ./install.sh`, where the serial comes from `adb devices`.
- **"signed with a different key".** You have a copy you built yourself and are installing a release, or the other way around. Uninstall it first, that also clears the saved server and sign-in.
- **No jellyfin tile.** Run the installer again, it turns the accessibility service back on. The bike also has to be set to english.

## Limitations

- It finds things on screen by peloton's text labels, so it probably only works with the bike set to english.
- A peloton update could move things around and break it, it doesn't rely on anything official.
- Peloton only tracks the workout if you hit start workout, same as with youtube.
- Opening the android settings in the middle of a ride closes the player, you just tap the tile again after.
- Not tested on the tread or the guide.

## Building it yourself

You need jdk 17 or newer and the android sdk, with `ANDROID_HOME` pointing at the sdk.
Then from the repo you build the debug apk and hand it to the installer:

```sh
./gradlew assembleDebug
./install/install.sh app/build/outputs/apk/debug/app-debug.apk
```

On windows it's `gradlew.bat assembleDebug` and then `install\install.bat app\build\outputs\apk\debug\app-debug.apk`.

`./gradlew testDebugUnitTest lintDebug` runs the tests and lint, same as the github action does on every push.

`./gradlew assembleRelease` only makes an installable apk if there's a `keystore.properties` in the project root with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`, otherwise it comes out unsigned.
A build you make yourself is signed with a different key than the releases, so switching between the two means uninstalling first.

## License

MIT, see [LICENSE](LICENSE).
This isn't affiliated with peloton or jellyfin.
