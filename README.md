<p align="center">
  <img src="docs/media/logo.png" width="104" alt="Логотип AI Code Screening">
</p>
<h1 align="center">AI Code Screening</h1>
<p align="center">Подготовка к техническому интервью по коду из GitHub</p>
<p align="center">
  <a href="https://github.com/Royal17x/candidate-screening/releases/latest">Скачать APK</a>
  · <a href="https://github.com/Royal17x/candidate-screening-backend">Запустить сервер</a>
  · <a href="https://github.com/Royal17x/candidate-screening/actions/workflows/ci.yml">Проверки проекта</a>
</p>

Вставьте ссылку на открытый репозиторий GitHub, выберите роль и уровень кандидата. Приложение покажет, как устроен проект, какие места кода стоит обсудить и какие вопросы задать на интервью. Вопросы привязаны к файлам и строкам. Отчёт можно сохранить в PDF.

[Пользовательские истории](docs/user-stories.md) описывают сценарии гостя и интервьюера с аккаунтом.

## Попробовать приложение

1. Скачайте `AI-Code-Screening-release.apk` из [Releases](https://github.com/Royal17x/candidate-screening/releases/latest) и установите его на Android 8 или новее.
2. Нажмите «Начать», затем «Продолжить как гость».
3. Вставьте `https://github.com/android/architecture-samples` и нажмите «Запустить анализ». Когда появится отчёт, откройте вкладку «Вопросы».

Гостевой режим работает без регистрации и ключа GigaChat. Аккаунт синхронизирует историю между устройствами. В личном кабинете можно подключить свой ключ GigaChat, чтобы получать уточнённые вопросы по Kotlin-коду.

## Как это выглядит

<p align="center">
  <img src="docs/media/new-analysis.png" width="235" alt="Форма нового анализа с адресом GitHub, ролью и уровнем">
  <img src="docs/media/report.png" width="235" alt="Готовый отчёт по репозиторию Android Architecture Samples">
  <img src="docs/media/questions.png" width="235" alt="Вопросы для технического интервью со ссылками на код">
</p>

<details>
<summary>Короткая запись из Android-эмулятора</summary>

<p align="center">
  <img src="docs/media/guest-demo.gif" width="320" alt="Гость запускает анализ, открывает готовый отчёт и список вопросов">
</p>

</details>

## Запустить у себя

Готовый APK использует сервер проекта. Для разработки откройте папку `frontend/` в Android Studio. Порядок запуска и настройка адреса сервера есть в [README Android-клиента](frontend/README.md).

Сервер написан на Kotlin и Ktor, данные хранит PostgreSQL. [Отдельный репозиторий бэкенда](https://github.com/Royal17x/candidate-screening-backend) содержит Docker Compose, который запускает сервер и базу одной командой. Запросы и форматы ответов перечислены в [OpenAPI](docs/openapi.yaml). В [правилах анализа](docs/analysis-rubric.md) можно посмотреть, какие признаки в коде ищет сервер и как подбирает вопросы.

## Проверки и обновление сервера

Откройте вкладку **Checks** в pull request. Там отдельно видны тесты Android, Android Lint, сборка APK и проверки сервера с PostgreSQL. После успешной проверки `main` GitHub сохраняет пакет сервера в разделе **Artifacts**.

Чтобы установить версию из pull request, откройте запуск **Проверка проекта** и скачайте **android-debug-apk** в разделе **Artifacts**. Распакуйте ZIP и установите `app-debug.apk`. У тестовой сборки своя подпись, поэтому для установки поверх версии из RuStore или Releases потребуется сначала удалить её с устройства.

Новую версию для [GitHub Releases](https://github.com/Royal17x/candidate-screening/releases) собирает [сценарий выпуска Android](frontend/README.md#выпуск-в-github-releases).

Обновление VPS запускается вручную из **Actions → Обновление сервера → Run workflow**. Без отметки `deploy` можно проверить, что пакет для текущего коммита доступен. Для установки нужна предварительная [настройка VPS и окружения GitHub](docs/deployment.md).
