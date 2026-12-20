// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
  alias(libs.plugins.android.application) apply false
  alias(libs.plugins.kotlin.compose) apply false
  alias(libs.plugins.google.devtools.ksp) apply false
  alias(libs.plugins.secrets) apply false
  alias(libs.plugins.google.services) apply false
}

// =============================================================================
// AFRINA Automated Release Readiness & Secret Hygiene Tasks
// (Configuration-cache safe; never prints secret values or modifies signingConfigs)
// =============================================================================

tasks.register("verifyReleaseReadiness") {
  group = "verification"
  description = "Checks release signing environment variables, keystore file presence, and App Check config without printing secrets."

  val rootDirFile = layout.projectDirectory.asFile
  val keystorePathEnv = providers.environmentVariable("KEYSTORE_PATH")
  val storePasswordEnv = providers.environmentVariable("STORE_PASSWORD")
  val keyAliasEnv = providers.environmentVariable("ANDROID_KEY_ALIAS").orElse(providers.environmentVariable("KEY_ALIAS"))
  val keyPasswordEnv = providers.environmentVariable("ANDROID_KEY_PASSWORD").orElse(providers.environmentVariable("KEY_PASSWORD"))
  val strictRelease = providers.gradleProperty("strictRelease").map { it.equals("true", ignoreCase = true) }.orElse(false)

  doLast {
    val resolvedKeystore = keystorePathEnv.orNull?.takeIf { it.isNotBlank() }
      ?: File(rootDirFile, "my-upload-key.jks").absolutePath
    val keystoreFile = File(resolvedKeystore)
    val missing = mutableListOf<String>()

    if (!keystoreFile.exists() || keystoreFile.length() == 0L) {
      missing += "KEYSTORE_PATH (or my-upload-key.jks)"
    }
    if (storePasswordEnv.orNull.isNullOrBlank()) {
      missing += "STORE_PASSWORD"
    }
    if (keyAliasEnv.orNull.isNullOrBlank()) {
      missing += "ANDROID_KEY_ALIAS / KEY_ALIAS"
    }
    if (keyPasswordEnv.orNull.isNullOrBlank()) {
      missing += "ANDROID_KEY_PASSWORD / KEY_PASSWORD"
    }

    val valuesDir = File(rootDirFile, "app/src/main/res/values")
    val hasRecaptchaKey = valuesDir.listFiles()
      ?.filter { it.extension == "xml" }
      ?.any { it.readText().contains("name=\"recaptcha_site_key\"") } == true

    logger.lifecycle("=== AFRINA Release Readiness Report ===")
    logger.lifecycle("Keystore file present: ${if (keystoreFile.exists() && keystoreFile.length() > 0L) "YES" else "NO"}")
    logger.lifecycle("STORE_PASSWORD: ${if (storePasswordEnv.orNull.isNullOrBlank()) "MISSING" else "SET"}")
    logger.lifecycle("KEY_ALIAS: ${if (keyAliasEnv.orNull.isNullOrBlank()) "MISSING" else "SET"}")
    logger.lifecycle("KEY_PASSWORD: ${if (keyPasswordEnv.orNull.isNullOrBlank()) "MISSING" else "SET"}")
    logger.lifecycle("App Check recaptcha_site_key resource: ${if (hasRecaptchaKey) "SET" else "MISSING (recommended before Play release)"}")

    if (missing.isNotEmpty()) {
      val message = "Release signing is NOT ready. Missing: ${missing.joinToString(", ")}"
      if (strictRelease.get()) {
        throw GradleException(message)
      } else {
        logger.warn("WARNING: $message")
      }
    } else {
      logger.lifecycle("RELEASE_SIGNING=READY")
    }
  }
}

tasks.register("verifyNoHardcodedSecrets") {
  group = "verification"
  description = "Scans production source files and CI workflows for high-confidence leaked secret patterns without printing matched values."

  val scanDirs = listOf(
    layout.projectDirectory.dir("app/src/main").asFile,
    layout.projectDirectory.dir("backend/src/main").asFile,
    layout.projectDirectory.dir(".github/workflows").asFile,
  )

  doLast {
    val patterns = linkedMapOf(
      "Google API Key" to Regex("""AIza[0-9A-Za-z_\-]{35}"""),
      "GitHub PAT" to Regex("""ghp_[0-9A-Za-z]{36}"""),
      "OpenAI/OpenRouter-style Secret" to Regex("""\bsk-(?:or-v1-)?[0-9A-Za-z_\-]{24,}\b"""),
      "Telegram Bot Token" to Regex("""\b[0-9]{8,10}:AA[0-9A-Za-z_\-]{33}\b"""),
      "Private Key Block" to Regex("""-----BEGIN (?:RSA |EC |DSA |OPENSSH )?PRIVATE KEY-----"""),
      "Slack Token" to Regex("""xox[baprs]-[0-9A-Za-z\-]{10,}"""),
    )
    val allowedExtensions = setOf("kt", "java", "xml", "yml", "yaml", "properties", "json")
    val findings = mutableListOf<String>()

    scanDirs.filter { it.exists() }.forEach { dir ->
      dir.walkTopDown()
        .filter { it.isFile && it.extension.lowercase() in allowedExtensions }
        .forEach { file ->
          file.readLines().forEachIndexed { idx, line ->
            patterns.forEach { (label, regex) ->
              if (regex.containsMatchIn(line)) {
                findings += "${file.path}:${idx + 1} -> potential $label"
              }
            }
          }
        }
    }

    if (findings.isNotEmpty()) {
      throw GradleException(
        "Potential hardcoded secrets detected (values redacted):\n" + findings.joinToString("\n")
      )
    }
    logger.lifecycle("SECRET_SCAN=CLEAN (0 high-confidence patterns found in production sources & workflows)")
  }
}

