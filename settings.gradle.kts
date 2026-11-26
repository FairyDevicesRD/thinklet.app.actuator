pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // THINKLET SDK は GitHub Packages で配布されている(取得には、read:packages の PAT が必要)
        // 認証情報は、github.properties(username / token)か、環境変数 GITHUB_ACTOR / GITHUB_TOKEN から読む
        // どちらも無くてもここでは失敗しない(依存の解決のときに 401 になる。手順は README を参照)
        maven {
            name = "GitHubPackages"
            setUrl("https://maven.pkg.github.com/FairyDevicesRD/thinklet.app.sdk")
            content {
                includeGroup("ai.fd.thinklet")
            }
            credentials {
                val properties = java.util.Properties()
                val propertiesFile = file("github.properties")
                if (propertiesFile.exists()) {
                    propertiesFile.inputStream().use { properties.load(it) }
                }
                // github.properties.sample をコピーして値を埋めていない(空欄のまま)ときは、環境変数を使う
                username = properties.getProperty("username")?.takeIf { it.isNotBlank() }
                    ?: System.getenv("GITHUB_ACTOR")
                    ?: ""
                password = properties.getProperty("token")?.takeIf { it.isNotBlank() }
                    ?: System.getenv("GITHUB_TOKEN")
                    ?: ""
            }
        }
    }
    versionCatalogs {
        create("thinkletLibs") {
            from(files("gradle/thinklet.versions.toml"))
        }
    }
}

rootProject.name = "Actuator"
include(":app")
