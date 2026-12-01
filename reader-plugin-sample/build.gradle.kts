plugins {
    alias(mihonx.plugins.android.application)
    alias(mihonx.plugins.spotless)
}

android {
    namespace = "kumiyomi.readerplugin.sample"

    defaultConfig {
        applicationId = "app.kumiyomi.readerplugin.sample"
        versionCode = 2
        versionName = "1.1"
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
