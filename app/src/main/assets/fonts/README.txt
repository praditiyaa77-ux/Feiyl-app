OPTIONAL APPLE EMOJI FONT

The APK source does not include Apple Color Emoji artwork or font data. The app can optionally try to load a font at:
  app/src/main/assets/fonts/AppleColorEmoji.ttf

Only add a font file if you have independently verified that you are allowed to use and redistribute it. The samuelngs/apple-emoji-ttf repository licenses its conversion tooling under MIT, but explicitly does not license Apple artwork/font data. Its prebuilt outputs target Linux/Windows, so Android rendering must be tested on the target device.

If the optional file is absent or cannot be loaded, Feiyl falls back to the existing locally bundled Fluent Emoji artwork and Android system glyphs.
