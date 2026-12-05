# Muse Profiles (Android)

A small multi-account container for [muse.ai](https://muse.ai): up to 10
profiles, each running in its own Android process with its own WebView
data directory, so cookies and storage are fully isolated per profile.

You sign in manually inside each profile. The app never reads, exports,
or transmits cookies or session data anywhere — it is just a browser
shell with separate jars per account.

Built automatically by GitHub Actions; the installable APK is attached
to the latest release (`build-<n>`).

## v2

- File chooser fixed (the "+" attach button in Muse works, incl.
  multi-select and mixed file types)
- Page fits the screen width (wide viewport + overview mode)
- Mic/camera permission bridge for voice input
- Popup windows fold back into the same profile
- Downloads via DownloadManager with the profile's cookies
- Keyboard resizes the view instead of covering the composer
