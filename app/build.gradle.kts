import java.util.Base64
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.roborazzi)
  alias(libs.plugins.secrets)
  alias(libs.plugins.firebase.appdistribution)
}

android {
  namespace = "com.example"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.aistudio.ahorrocompartido.pquzx"
    minSdk = 24
    targetSdk = 36
    // Play exige que cada subida tenga un versionCode mayor: sale de la cantidad de commits, que
    // solo crece. versionName es la versión del proyecto (la del Apps Script y los commits).
    versionCode = cantidadDeCommits()
    versionName = "8.5"
  }

  signingConfigs {
    // Firma de subida a Play. Local: la clave y sus contraseñas viven FUERA del repo, en
    // ~/.keys/finanzas-upload.{jks,properties} (ver tools/release/README.md). En CI: variables de
    // entorno. Sin ninguna de las dos, el build de release no se puede firmar (el debug sigue igual).
    create("release") {
      val claves = File(System.getProperty("user.home"), ".keys")
      val props = Properties().apply {
        val f = File(claves, "finanzas-upload.properties")
        if (f.exists()) f.inputStream().use { load(it) }
      }
      storeFile = file(System.getenv("KEYSTORE_PATH") ?: File(claves, "finanzas-upload.jks").path)
      storePassword = System.getenv("STORE_PASSWORD") ?: props.getProperty("storePassword")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD") ?: props.getProperty("keyPassword")
    }
    create("debugConfig") {
      val debugKeystore = file("${rootDir}/debug.keystore")
      val debugKeystoreBase64 = file("${rootDir}/debug.keystore.base64")

      if (!debugKeystore.exists() && debugKeystoreBase64.exists()) {
        try {
          val base64Content = debugKeystoreBase64.readText().trim()
          val decodedBytes = Base64.getDecoder().decode(base64Content)
          debugKeystore.writeBytes(decodedBytes)
        } catch (e: Exception) {
          logger.warn("Failed to decode debug.keystore.base64: ${e.message}")
        }
      }

      storeFile = debugKeystore
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      val debugKeystoreExists = file("${rootDir}/debug.keystore").exists() || 
                                file("${rootDir}/debug.keystore.base64").exists()
      if (debugKeystoreExists) {
        signingConfig = signingConfigs.getByName("debugConfig")
      }
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
      excludes += "META-INF/DEPENDENCIES"
      excludes += "META-INF/LICENSE*"
      excludes += "META-INF/NOTICE*"
      excludes += "META-INF/INDEX.LIST"
    }
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      // Las pruebas "de oro" (capturas y caracterización, `com.example.golden`) no verifican nada
      // solas: graban resultados para comparar dos versiones del código. Corren solo con
      // `-Pgolden` (ver tools/verificacion/README.md).
      all { if (!project.hasProperty("golden")) it.exclude("**/golden/**") }
    }
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  // El plugin hornea en BuildConfig TODAS las claves del .env, y el APK se puede abrir. La app no
  // usa ninguna clave de Gemini (el mensaje del día lo genera el Apps Script con la suya, en Script
  // Properties): sin esto, una GEMINI_API_KEY que quedó en el .env viajaba dentro del APK.
  ignoreList.add("GEMINI_API_KEY")
}

// Distribución sin costo a testers (ver features/actualizaciones-sin-costo.md, Nivel 1).
// No requiere google-services.json: el App ID y las credenciales de servicio llegan por variables
// de entorno (secrets de GitHub Actions en CI; vacíos en un build local, que simplemente no podrá
// correr `appDistributionUploadRelease` hasta configurarlas).
firebaseAppDistributionDefault {
  appId = System.getenv("FIREBASE_APP_ID") ?: ""
  serviceCredentialsFile = System.getenv("FIREBASE_SERVICE_CREDENTIALS_FILE") ?: ""
  releaseNotes = System.getenv("FIREBASE_RELEASE_NOTES") ?: "Nueva versión disponible."
  groups = System.getenv("FIREBASE_TESTER_GROUPS") ?: ""
}

dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.coil.compose)
  implementation(libs.accompanist.permissions)
  implementation(libs.androidx.exifinterface)
  implementation(libs.converter.moshi)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.retrofit)
  implementation(libs.androidx.work.runtime.ktx)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.okhttp.mockwebserver)
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi)
  testImplementation(libs.roborazzi.compose)
  testImplementation(libs.roborazzi.junit.rule)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
}

/** Cantidad de commits de HEAD: el versionCode, que Play exige creciente. 1 si no hay git. */
fun cantidadDeCommits(): Int = try {
  providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
    .standardOutput.asText.get().trim().toInt()
} catch (e: Exception) {
  1
}
