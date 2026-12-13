# WorldTV uses no reflection, serialization or JNI of its own, so R8's defaults and the
# libraries' bundled rules are enough. Crash reports are read on the companion website, so their
# stack traces keep the real names.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
