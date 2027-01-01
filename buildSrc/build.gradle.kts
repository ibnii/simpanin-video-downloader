plugins { `kotlin-dsl` }

repositories {
    gradlePluginPortal()
    mavenCentral()
}

dependencies {
    implementation(libs.commons.compress)
    implementation(libs.xz)
}
