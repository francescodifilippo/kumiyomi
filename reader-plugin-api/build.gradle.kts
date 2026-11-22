plugins {
    alias(mihonx.plugins.android.library)
    alias(mihonx.plugins.spotless)
}

android {
    namespace = "kumiyomi.readerplugin.api"

    defaultConfig {
        consumerProguardFiles("consumer-proguard.pro")
    }
}
