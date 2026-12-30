## 0.1.0 - 0.1.1

- Kotlin plugin with Pigeon and the Clover Android SDK 343, through Gradle.
- `CloverReceipt` with text, columns, lines, feed, QR Code, barcodes and images.
- `Clover.printer` with `isSupported`, `status()`, `print()`, `preview()` and shortcuts.
- Live status of the receipt (`job.status` and `job.done()`) and of the printer (`statusStream`).
- Outside a Clover, printing throws `CloverPrinterException` and the app keeps running.
