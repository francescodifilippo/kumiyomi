plugins {
    alias(mihonx.plugins.android.application)
    alias(mihonx.plugins.spotless)
}

android {
    namespace = "kumiyomi.readerplugin.sample"

    defaultConfig {
        applicationId = "app.kumiyomi.readerplugin.sample"
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        named("release") {
            // A sample to install by hand; the debug key is enough to trust it
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

dependencies {
    // The app provides the API at runtime
    compileOnly(projects.readerPluginApi)
}
