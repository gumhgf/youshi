pluginManagement {
    repositories {
        maven { url = uri("http://127.0.0.1:18082/portal"); isAllowInsecureProtocol = true }
        maven { url = uri("http://127.0.0.1:18082/google"); isAllowInsecureProtocol = true }
        maven { url = uri("http://127.0.0.1:18082/central"); isAllowInsecureProtocol = true }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("http://127.0.0.1:18082/google"); isAllowInsecureProtocol = true }
        maven { url = uri("http://127.0.0.1:18082/central"); isAllowInsecureProtocol = true }
    }
}

rootProject.name = "softglass"
