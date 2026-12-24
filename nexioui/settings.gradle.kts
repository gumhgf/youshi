pluginManagement {
    repositories {
        maven { url = uri("http://127.0.0.1:18082/portal"); isAllowInsecureProtocol = true }
        maven { url = uri("http://127.0.0.1:18082/google"); isAllowInsecureProtocol = true }
        maven { url = uri("http://127.0.0.1:18082/central"); isAllowInsecureProtocol = true }
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.PREFER_SETTINGS)
    repositories {
        maven { url = uri("http://127.0.0.1:18082/google"); isAllowInsecureProtocol = true }
        maven { url = uri("http://127.0.0.1:18082/central"); isAllowInsecureProtocol = true }
        // 柔光玻璃材质库（独立仓库，tag 触发 JitPack 构建）
        maven("http://127.0.0.1:18082/jitpack") {
            isAllowInsecureProtocol = true
            content { includeGroupByRegex("com\\.github\\.HaoZai000.*") }
        }
    }
}

rootProject.name = "nexioui"
include(":nexioui")
// fork vendored 树不含 :gallery 组件画廊（上游有，本地不需要）。

// 本地有 SoftGlass 源码时走复合构建，否则回落到 JitPack 坐标。
val softglassSource = file("../softglass")
if (softglassSource.resolve("build.gradle.kts").exists()) {
    includeBuild(softglassSource) {
        dependencySubstitution {
            substitute(module("com.github.HaoZai000.SoftGlass:softglass")).using(project(":"))
        }
    }
}
