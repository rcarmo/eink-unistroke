// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    id("com.android.application") version "8.7.3" apply false
    id("com.android.library") version "8.0.0" apply false
         
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
allprojects {
    layout.buildDirectory.set(file(System.getenv("NOMAD_BUILD_ROOT") + "/" + (if (project == rootProject) "root" else project.name)))
}
