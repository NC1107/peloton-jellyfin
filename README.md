# jellyfin ride

Puts jellyfin inside the peloton ride screen, so you can watch your own stuff while the workout stats, timer, and all the other peloton controls stay on screen.

It adds a jellyfin tile to the entertainment page.
You tap it, it opens peloton's normal ride screen the same way the youtube tile does, then it lays jellyfin's web player over the spot where youtube would play.
The youtube tile still works like before.

## How it works

It's basically an accessibility service, same kind of thing screen readers use.
It reads what peloton has on screen, draws the jellyfin tile and player on top, and gets out of the way when peloton shows something.

- Popups like bluetooth, heart rate, and guidance cut a hole in the player and dim it the same way peloton does, so you can still use them.
- The player stretches into the empty space above and below the video area.
- The round button beside the player switches to a bigger theater mode that keeps the stats bar visible.
- Holding that button down lets you change servers.

Nothing gets sent anywhere except your own jellyfin server.

## What you need

- A peloton bike or bike+ (tested on a bike running android 10, model TTR01).
- A jellyfin server the bike can reach.
- A computer and a usb cable for the install, the peloton can't install apps on its own.
- [android platform-tools](https://developer.android.com/tools/releases/platform-tools), which is where `adb` comes from.

## Install

### 1. Turn on usb debugging on the peloton

The menus move around a bit between peloton versions, but it's roughly this:

1. Tap **Settings** in the top right, then **Device Settings** to get to the android settings.
2. Go to **About tablet** and tap **Build number** seven times, which turns on developer options.
3. Go back to **System > Developer options** and turn on **USB debugging**.
4. Plug the computer into the usb port on the back of the screen.
5. Accept the "Allow USB debugging" prompt on the bike.

### 2. Run the installer

Download the latest release and unzip it.

On mac or linux:

```sh
./install.sh
```

On windows you can just double click `install.bat`.

The script installs the apk, gives it permission to see when the ride screen opens, and turns on the accessibility service.

### 3. Set it up on the bike

Open **Entertainment** and tap the jellyfin tile.
The first time it asks for your server address, which is whatever you type into a browser to open jellyfin, like `jellyfin.example.com` or `192.168.1.10:8096`.
After that you sign in on jellyfin's own login page like normal.

You can unplug the computer after this, it doesn't need it again.

## Updating

Download the new release and run the installer again, your server and login stay.

## Uninstalling

```sh
adb uninstall app.jellyfinride
```

## Limitations

- It finds things on screen by peloton's text labels, so it probably only works with the bike set to english.
- A peloton update could move things around and break it, it doesn't rely on anything official.
- Peloton only tracks the workout if you hit start workout, same as with youtube.
- Not tested on the tread or the guide.

## Building it yourself

You need jdk 17 or newer and the android sdk, with `ANDROID_HOME` pointing at the sdk.
Then from the repo you build the debug apk and hand it to the installer:

```sh
./gradlew assembleDebug
./install/install.sh app/build/outputs/apk/debug/app-debug.apk
```

On windows it's `gradlew.bat assembleDebug` and then `install\install.bat app\build\outputs\apk\debug\app-debug.apk`.

`./gradlew assembleRelease` only makes an installable apk if there's a `keystore.properties` in the project root with `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`, otherwise it comes out unsigned.
A build you make yourself is signed with a different key than the releases, so switching between the two means uninstalling first.

This isn't affiliated with peloton or jellyfin.
