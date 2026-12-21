# jellyfin ride - jellyfin on the peloton bike

Watch your own movies and shows from jellyfin on a peloton bike or bike+, inside the ride screen, so the workout stats, timer, and the rest of the peloton controls stay on screen.
No root, no custom launcher, the peloton software stays the way it is.

![The jellyfin tile on the peloton entertainment page](docs/entertainment-tile.png)

It adds a jellyfin tile to the entertainment page.
You tap it, it opens peloton's normal ride screen the same way the youtube tile does, then it lays jellyfin's web player over the spot where youtube would play.
The youtube tile still works like before.

## Quick start

1. On the peloton, turn on usb debugging ([steps below](#1-turn-on-usb-debugging-on-the-peloton)) and plug it into a computer.
2. Download the zip from the [latest release](https://github.com/NC1107/peloton-jellyfin/releases/latest), unzip it, and run `install.sh` (mac or linux) or double click `install.bat` (windows).
3. On the bike, open **Entertainment**, tap the jellyfin tile, and type in your server address.

That's pretty much it, the computer isn't needed after that.

## What you need

- A peloton bike or bike+, tested on a bike (model TTR01) running android 10.
- A jellyfin server the bike can reach, on your network or over the internet.
- A computer with a usb cable for the install, mac, windows, or linux.

The installer downloads google's `adb` tool on its own if you don't have it already.

## Install

### 1. Turn on usb debugging on the peloton

1. Tap **Settings** in the top right corner, then **Device Settings**, which opens the android settings.
2. Go to **System > About tablet** and tap **Build number** seven times, that turns on developer options.
3. Go back to **System > Developer options** and turn on **USB debugging**.
4. Plug the computer into the usb port on the back of the screen.
5. Tap **Allow** on the "Allow USB debugging?" prompt on the bike.

### 2. Run the installer

Download the zip from the [latest release](https://github.com/NC1107/peloton-jellyfin/releases/latest) and unzip it.

On mac or linux you open a terminal in the unzipped folder and run:

```sh
./install.sh
```

On windows you just double click `install.bat`.

The script installs the app, lets it see when the ride screen opens, and turns on the accessibility service.
It tells you what to do if it gets stuck, like when the bike is still waiting on the allow prompt.

### 3. Set it up on the bike

Open **Entertainment** and tap the jellyfin tile.
The first time it asks for your server address, which is whatever you type into a browser to open jellyfin, like `jellyfin.example.com` or `192.168.1.10:8096`.
After that you sign in on jellyfin's own login page like normal.

![The server setup screen inside the ride screen](docs/setup.png)

## Using it

- Popups like bluetooth, heart rate, and guidance show over the player and dim it the same way peloton does, so you can still use them.
- The round button beside the player switches to a bigger theater mode that covers peloton's top bar but keeps the stats visible, you tap it again to get the top bar back.
- Holding that button down lets you change servers.
- Peloton only records the workout if you hit start workout, same as with youtube.

## Updating

You download the new release and run the installer again, your server and login stay.

## Uninstalling

```sh
adb uninstall app.jellyfinride
```

## FAQ

**Does it need root?**
No, it's a normal app plus an accessibility service, which is the same kind of thing screen readers use. It reads what peloton has on screen and draws the jellyfin tile and player on top.

**Does it send my data anywhere?**
No, it only talks to your own jellyfin server.

**Will a peloton update break it?**
It could, it finds things on screen by peloton's labels and doesn't rely on anything official. If an update breaks it, open an issue.

**Does it work on the tread or the guide?**
Probably not as is, it's only been tested on the bike.

**What about plex or emby?**
It only does jellyfin right now.

## Troubleshooting

- **The installer keeps waiting for the peloton.** It's usually the cable, a lot of usb cables only charge, so try another one or a different port on the computer. If it says to tap allow, the prompt is on the bike's screen.
- **"More than one device is connected".** Unplug the other phone or tablet, or pick the bike with `ANDROID_SERIAL=<serial> ./install.sh`, where the serial comes from `adb devices`.
- **"signed with a different key".** You have a copy you built yourself and are installing a release, or the other way around. Uninstall it first, that also clears the saved server and sign-in.
- **No jellyfin tile.** Run the installer again, it turns the accessibility service back on. The bike also has to be set to english, since it finds things by peloton's english labels.
- **The player closed.** Opening the android settings in the middle of a ride closes it, you just tap the tile again after.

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
