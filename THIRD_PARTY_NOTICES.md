# Сторонние компоненты

Лицензия Vako Player применяется к собственному коду проекта. Она не меняет условий сторонних компонентов.

| Компонент | Использование | Лицензия |
| --- | --- | --- |
| [vladimir120307-droid/yandex-music-downloader](https://github.com/vladimir120307-droid/yandex-music-downloader) | Основа переработанных для Android клиента Яндекс Музыки и загрузчика аудио; независимый проект, не официальный SDK Яндекса | MIT, [полный текст и авторство](THIRD_PARTY_LICENSE.md) |
| [AndroidX и Jetpack Compose](https://github.com/androidx/androidx) | Интерфейс, Activity и вспомогательные библиотеки | Apache License 2.0, [текст](licenses/APACHE-2.0.txt) |
| [AndroidX Media3](https://github.com/androidx/media) | Воспроизведение видео | Apache License 2.0, [текст](licenses/APACHE-2.0.txt) |
| [Kotlin](https://github.com/JetBrains/kotlin) | Язык и стандартная библиотека | Apache License 2.0, [текст](licenses/APACHE-2.0.txt) |
| [Gradle Wrapper](https://github.com/gradle/gradle) | Воспроизводимая сборка | Apache License 2.0, [текст](licenses/APACHE-2.0.txt) |
| [Material Symbols Rounded by Google](https://github.com/google/material-design-icons) | 36 выбранных локальных векторных значков интерфейса из `symbols/web/*/materialsymbolsrounded/*_24px.svg`, upstream `10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7` (30.11.2026) | Apache License 2.0, [полный текст](licenses/material-design-icons-APACHE-2.0.txt) |

Точные версии прямых зависимостей зафиксированы в `app/build.gradle.kts` и корневом `build.gradle.kts`; транзитивные зависимости определяются Gradle. Android SDK и системные API не включены в исходники репозитория.
