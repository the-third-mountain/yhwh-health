# YHWH Health

The **Walk** tab shows today’s steps, estimated distance, and a seven-day
chart. Open **View step history** for saved daily totals. An existing install
carries forward the most recent day the previous version saved.

Allow physical activity access to record steps. The app needs a hardware step
counter or step detector. Distance uses 0.75 metres per step. Tracking runs
in the background with Android’s ongoing notification, including with the
screen off. Android may batch sensor readings until the phone wakes. The
service can also restart after reboot when access remains granted. Android’s
app and permission controls remain available.

**Diet** keeps daily tallies and recent entries on this device. **Big Dark
Terror** shows estimated sleep sessions after you enable automatic detection
on a phone with Google Play services. Sleep and diet entries stay on-device.

At rest, YHWH alternates his two commands about every ten minutes. Android can
delay these alerts while idle. During a walk he makes his first promise as soon
as the phone reports movement and repeats about once a minute. From 8 p.m.
through 5:59 a.m. local time, he starts with the stars and alternates that line
with the land promise. The app determines night by the phone’s clock.

## Build

Run `make build` with JDK 21 and Android SDK platform 36. On NixOS,
the supplied `shell.nix` can provide both. Run `make check` for the tests.
Use `make install` to install the APK to `~/.local/share` and add the
`yhwh-health` command to `~/.local/bin`. `make device` installs the debug
APK on an adb-connected Android 8.0 or newer device. Use `make uninstall`
to remove the host command and its APK.

The build clones the El source into `src/yhwh-el` for its brand image
and copy. Set `EL_SOURCE` to use an existing checkout.

Run `make apk-publish` (or `make publish-apk`) to build and publish the debug
APK to the YHWH Android download page. Authenticate Wrangler to the site's
Cloudflare account first. The target uses sibling `yhwh` and `the-third-mountain`
checkouts or clones them into `src/`. Set `APK_PUBLISHER_SOURCE` to use another
`yhwh` checkout. Publish with the same Android debug signing key so
existing dogfood installs can update in place.

## Backdrop

The built-in ImageGen tool created the
[desert-night backdrop](src/main/res/drawable-nodpi/night_walk.webp) from this prompt.

> Create a portrait 4:5 photographic background for a minimalist walking app. A quiet path winds through a rocky desert in the southern Levant at night, with layered mountain silhouettes and a soft Milky Way fading into ink-purple sky. Keep the top third very dark and quiet for white text. Set the horizon low, with subdued lilac highlights on the stone and the path legible near the bottom. Realistic night photography, restrained contrast, subtle grain. No people, lettering, symbols, or UI.
