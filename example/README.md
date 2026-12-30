# clover_printer example

One button per feature: status, text, size, alignment, line, feed, columns, QR Code, barcode, image,
full receipt and handled errors. The code behind each button is in [lib/demos.dart](lib/demos.dart)
and [lib/status_demos.dart](lib/status_demos.dart).

```bash
flutter run
```

At the top of the screen, choose what the buttons do:

- **Print:** sends the receipt to the Clover printer.
- **Preview 58 mm / 80 mm:** shows the receipt on screen. Works on any Android device.
