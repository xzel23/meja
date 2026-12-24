plugins {
    id("application")
}

project.description = "Meja spreadsheet library - samples (JavaFX)"

java {
    withJavadocJar()
    withSourcesJar()
}

dependencies {
    implementation(project(":meja-core"))
    implementation(project(":meja-generic"))
    implementation(project(":meja-poi"))
    implementation(project(":meja-ui"))
    implementation(project(":meja-fx"))

    implementation(rootProject.libs.dua3.utility)
    implementation(rootProject.libs.log4j.api)
    implementation(platform(rootProject.libs.slb4j.bom))
    implementation(rootProject.libs.slb4j)
    implementation(rootProject.libs.dua3.utility.fx)
    implementation(rootProject.libs.dua3.utility.fx.controls)
    implementation(rootProject.libs.dua3.utility.fx.icons.ikonli)
    implementation(platform(rootProject.libs.ikonli.bom))
    implementation(rootProject.libs.ikonli.materialdesign2)
}

tasks.register<JavaExec>("runFxExcelViewer") {
    description = "Run the FxExcelViewer sample application."
    group = ApplicationPlugin.APPLICATION_GROUP
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.dua3.meja.fx.samples.FxExcelViewer")
    enableAssertions = true
}

tasks.register<JavaExec>("runFxKitchenSink") {
    description = "Run the FxKitchenSink sample application."
    group = ApplicationPlugin.APPLICATION_GROUP
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.dua3.meja.fx.samples.FxKitchenSink")
    enableAssertions = true
}

tasks.register<JavaExec>("runFxShowTestXlsx") {
    description = "Run the FxShowTestXlsx sample application."
    group = ApplicationPlugin.APPLICATION_GROUP
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.dua3.meja.fx.samples.FxShowTestXlsx")
    enableAssertions = true
}
