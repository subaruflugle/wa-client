# Third party notices

This app is built on other people's work.

| Component | Licence | Used for |
| --- | --- | --- |
| [whatsmeow](https://github.com/tulir/whatsmeow) | MPL-2.0 | WhatsApp multi-device protocol |
| [go.mau.fi/libsignal](https://pkg.go.dev/go.mau.fi/libsignal) | GPL-3.0 | Signal protocol implementation |
| [mattn/go-sqlite3](https://github.com/mattn/go-sqlite3) | MIT | Session database |
| [google.golang.org/protobuf](https://github.com/protocolbuffers/protobuf-go) | BSD-3-Clause | Protocol buffers |
| [ZXing](https://github.com/zxing/zxing) | Apache-2.0 | QR code generation |
| AndroidX / Material Components | Apache-2.0 | UI |

whatsmeow is used unmodified, as a Go module dependency. Its source is available at the
link above; the version in use is the one recorded in `wabridge/go.mod` at build time.

Because the shipped APK links GPL-3.0 code, the APK as a whole is distributed under
GPL-3.0, and the complete source is this repository.
