# WorldTV uses no reflection, serialization or JNI of its own, so R8's defaults and the
# libraries' bundled rules are enough. Keep stack traces readable in crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
