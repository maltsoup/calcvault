plugins {
    id("com.android.library")
}

android {
    namespace = "com.lody.virtual"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
    }

    sourceSets {
        getByName("main") {
            // Prebuilt from src/main/jni (ndk-build cannot run from a workspace path containing
            // spaces). Rebuild with scripts/build-virtualapp-native.sh; the native source stays
            // in this module.
            jniLibs.srcDirs("src/main/jniLibs")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        aidl = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    api("me.weishu.exposed:exposed-core:0.8.1") {
        exclude(group = "me.weishu", module = "free_reflection")
        exclude(group = "me.weishu", module = "epic")
        exclude(group = "me.weishu.exposed", module = "exposed-xposedapi")
    }
    implementation("me.weishu:free_reflection:3.0.1")
    implementation("me.weishu:epic:0.11.1")
    implementation("me.weishu.exposed:exposed-xposedapi:0.4.6")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")
}
