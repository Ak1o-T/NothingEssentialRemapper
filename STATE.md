# Состояние: NothingEssentialRemapper

Обновлено: 2026-12-26

## Что это
Ремаппер кнопки Nothing Essential Key (4 жеста: 1×, 2×, 3×, long press), режимы Accessibility и Shizuku, без root. Package `com.nothing.essentialremapper`.

## Сейчас
- Версия v1.1.0 (versionCode 3), ветка `main`.
- Добавлена настройка стекла и блюра для HUD-оверлеев (Top Pill, Edge Card, Corner Chip) по аналогии с NothingLayer: оттенок (`Nothing` / `Material You`), перцептивные ползунки размытия (`p^1.5`, 0–100%) и непрозрачности (`p^1.6`, 0–100%), тумблер обводки стекла, 4 пресета (`Clear`, `Balanced`, `Frosted`, `Ultra`) + пресет синхронизации с модулем `NothingLayer` (ContentProvider → Root `content call` → `/data/misc/*/prefs/.../blur_prefs.xml` fallback и авто-обновление).
- `build.sh`: путь `BUILD_ENV` обновлён на `/home/ak1o/Projects/Android/NothingLayer/build_env`.
- APK: `bin/NothingEssentialRemapper.apk` (816 КБ, собран 26 дек).
- Сборка `./build.sh`, README двуязычный (EN/RU).

## Следующие шаги
- Проверить на устройстве живое превью стекла и синхронизацию с NothingLayer.
- (опционально) Добавить `com.nothing.essentialremapper` в `ALLOWED_PACKAGES` в `NothingLayer/PrefsProvider.java` для синхронизации без Root.

## Грабли
- Сборка без Gradle: `BUILD_ENV` указывает на `NothingLayer/build_env`, `tools/kotlinc` локально в проекте.
- `bin/` и `tools/` в `.gitignore`.
