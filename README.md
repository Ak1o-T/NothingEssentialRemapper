# Essential Remapper

A lightweight, native Android remapper for the **Nothing Essential Key**, styled after **Nothing OS** (`768 KB` R8-optimized APK, pure Kotlin + Android SDK, no bloat).

[Русская версия ниже ↓](#essential-remapper-ru)

---

## Features

- **4 Hardware Gestures:** Single press (`1×`), Double press (`2×`), Triple press (`3×`), and Long press (`HOLD`) with configurable timings and live key calibration (Auto-Detect Key).
- **No Root Required:**
  - **Standard mode (Accessibility):** Works out of the box when the screen is on (`EssentialAccessibilityService`).
  - **Shizuku mode (no Root):** Enables/disables built-in *Essential Space*, triggers **Circle to Search** (`contextual_search`), and runs privileged shell commands or non-exported activities.
  - **Root mode (optional):** Monitors `/dev/input/event*` via `RootInputService` so gestures also work when the screen is off.
- **Rich Action Set:**
  - **System & Quick Actions:** Circle to Search, Flashlight, Camera, Screenshot, Volume Up/Down/Mute/Panel, Brightness Up/Down, Ringer Cycle, Do Not Disturb (DND), Voice Assistant, Media Play/Pause/Next/Previous.
  - **Apps & Power User:** Launch App, **Apps Column** (floating Nothing-styled app dock), App Shortcut, Specific Activity, Custom Shell Command.
- **Customizable Nothing OS HUD:**
  - Multiple HUD styles with live interactive preview directly in Overlay settings (position, scale, opacity, accent, animations, etc.).
- **Native Nothing OS UI & Themes:**
  - **System**, **Dark** (`Nothing OS Dark`), **Light** (`Nothing OS Light`), and **Material** (Material You dynamic colors) + customizable accent colors.
  - Automatic **Nothing OS Extra Dark / AMOLED** adaptation across System, Dark, and Material modes, updating immediately on resume without restarting the app.
  - Built-in **English** and **Russian** localization.

## Requirements & Setup

- Android 12+ (`minSdk 31`, `targetSdk 35`) — designed for Nothing OS devices with the Essential Key.
- Enable **Essential Remapper** in Android **Accessibility Settings**.
- *(Optional)* Grant **Display over other apps** for the floating HUD & Apps Column, and **Do Not Disturb access** for DND/Ringer actions.
- *(Optional)* Connect **Shizuku** (or run `pm disable-user --user 0` via ADB) to disable the stock Essential Space app and use Circle to Search without Root.

## Building from Source

The project builds directly with `aapt2`, `kotlinc`, `R8`, and `uber-apk-signer` (no Gradle required):

```bash
./build.sh
```

> Make sure `BUILD_ENV` in `build.sh` points to your Android SDK `android.jar`, `aapt2`, `r8.jar`, `uber-apk-signer.jar`, and JDK 17, and `tools/kotlinc` contains the Kotlin compiler.

## License

Licensed under the [GNU General Public License v3.0](LICENSE).

---

<a id="essential-remapper-ru"></a>

# Essential Remapper (RU)

Лёгкий нативный ремаппер аппаратной кнопки **Nothing Essential Key** в стиле **Nothing OS** (чистый Kotlin + Android SDK, оптимизированная R8-сборка весом **768 КБ**).

## Возможности

- **4 жеста кнопки:** Одиночное (`1×`), Двойное (`2×`), Тройное (`3×`) и Долгое нажатие (`HOLD`) с настройкой задержек и автокалибровкой кнопки.
- **Работает без Root-прав:**
  - **Базовый режим (Accessibility):** Перехват нажатий при включённом экране через `EssentialAccessibilityService`.
  - **Режим Shizuku (без Root):** Отключение/включение системного *Essential Space*, запуск **Circle to Search** (`contextual_search`), выполнение shell-команд и запуск неэкспортируемых Activity.
  - **Root-режим (опционально):** Фоновый сервис `RootInputService` отслеживает `/dev/input/event*` и позволяет кнопке работать даже при выключенном экране.
- **Поддерживаемые действия:**
  - **Система:** Circle to Search, Фонарик, Камера, Скриншот, Громкость (+ / − / Mute / панель), Яркость (+ / −), Режим звонка, Не беспокоить (DND), Голосовой ассистент, Управление медиа (Play/Pause, След., Пред.).
  - **Приложения и команды:** Запуск приложения, **Колонка приложений (Apps Column)**, Ярлык приложения, Конкретная Activity, Shell-команда.
- **Настраиваемый HUD-оверлей:**
  - Несколько стилей уведомлений с живым предпросмотром прямо в настройках оверлея (позиция, масштаб, прозрачность, цвет и др.).
- **Интерфейс и темы Nothing OS:**
  - Темы **Система**, **Тёмная** (`Nothing OS Dark`), **Светлая** (`Nothing OS Light`) и **Material** (Material You) с выбором цвета акцента.
  - Автоматическая адаптация под системный **AMOLED / Особый тёмный режим** Nothing OS (в темах «Система», «Тёмная» и «Material») с мгновенным обновлением без перезапуска приложения.
  - Полная локализация на **русский** и **английский** языки.

## Установка и настройка

1. Установите APK из раздела [Releases](../../releases) (требуется Android 12+ / API 31+).
2. Включите службу **Essential Remapper** в настройках **Специальных возможностей (Accessibility)**.
3. *(Опционально)* Выдайте разрешения **Поверх других окон** (для HUD и Apps Column) и **Доступ к режиму «Не беспокоить»**.
4. *(Опционально)* Подключите **Shizuku** (работает без Root через беспроводную отладку), чтобы отключить стандартный Essential Space и использовать Circle to Search.

## Сборка из исходников

Проект собирается напрямую через `aapt2`, `kotlinc`, `R8` и `uber-apk-signer` без Gradle:

```bash
./build.sh
```

> Перед сборкой убедитесь, что в `build.sh` переменная `BUILD_ENV` указывает на каталог с `android.jar`, `aapt2`, `r8.jar`, `uber-apk-signer.jar` и JDK 17, а в `tools/kotlinc` находится компилятор Kotlin.

## Лицензия

Проект распространяется под лицензией [GNU General Public License v3.0](LICENSE).
