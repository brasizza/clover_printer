# O job de impressão é enviado ao Clover Engine, em outro processo, como Parcelable.
# O Engine recria o objeto pelo nome da classe. Se o R8 renomear estas classes, a
# impressão falha somente em release.
-keep class com.clover.sdk.v1.printer.** { *; }
-keep class com.clover.sdk.v1.ResultStatus { *; }
