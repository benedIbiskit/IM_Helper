# IM_Helper

Персональный медицинский помощник для Android 8+. Ведёт локальный профиль, историю измерений, записи к врачу и список лекарств. Поддерживает шагомер и Bluetooth LE. Для разработки используйте вымышленные данные.

## Запуск

Установите Android SDK 37 и JDK 25. Укажите путь к SDK через ANDROID_HOME или local.properties. Откройте корень проекта в Android Studio либо запустите в PowerShell

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\gradlew.bat installDebug
.\gradlew.bat connectedDebugAndroidTest
```

Последние две команды требуют эмулятор или устройство. В Linux используйте bash gradlew. APK находится в app/build/outputs/apk/debug.

## Работа с изменениями

Автор выбирает issue на [неделю](docs/plan.md), заводит ветку codex/<тема>, делает небольшие коммиты по Conventional Commits (например, feat(pills): add search), открывает PR с Closes #номер. Ревьюер проверяет тесты, интерфейс и отсутствие персональных данных в логах. Ответственный за релиз после проверки main обновляет versionCode, versionName и [журнал](CHANGELOG.md), ставит тег vX.Y.Z и сверяет подпись APK перед загрузкой в RuStore. Секреты и файлы ключей в Git не добавлять.

[Исходные метрики и методика](docs/metrics.md)

[Доска недели](https://github.com/users/benedIbiskit/projects/1/views/1?layout=board) · [Защита данных и подписание](docs/release.md)
