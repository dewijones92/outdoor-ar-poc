import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsEnvSpec
import org.jetbrains.kotlin.gradle.targets.js.nodejs.NodeJsPlugin
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnPlugin
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootEnvSpec

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
}

allprojects {
    plugins.withType<NodeJsPlugin> {
        extensions.getByType<NodeJsEnvSpec>().downloadBaseUrl.apply {
            unsetConvention()
            set(null as String?)
        }
    }
    plugins.withType<YarnPlugin> {
        extensions.getByType<YarnRootEnvSpec>().downloadBaseUrl.apply {
            unsetConvention()
            set(null as String?)
        }
    }
}
