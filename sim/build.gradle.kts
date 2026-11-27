plugins {
  alias(libs.plugins.kotlin.jvm)
  application
}

kotlin {
  jvmToolchain(17)
}

application {
  mainClass.set("ludo.sim.MainKt")
}

dependencies {
  implementation(project(":engine"))
  testImplementation(libs.junit)
}
