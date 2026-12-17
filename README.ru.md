# Edge Volume

[English](README.md) · [Українська](README.uk.md) · **Русский**

Проведи пальцем вверх или вниз вдоль края экрана, чтобы изменить громкость. Двойное касание края открывает микшер.

<p align="center">
  <img src="docs/demos/gesture-and-mixer.gif" alt="Изменение громкости жестом и открытие микшера двойным касанием" width="220">
  <img src="docs/screenshots/mixer.webp" alt="Развёрнутый микшер громкости" width="220">
  <img src="docs/screenshots/indicator.webp" alt="Стили индикатора громкости и предпросмотр" width="220">
</p>

## Как пользоваться

На Android 10 или новее разреши показ поверх других приложений и включи жесты. Выбери край экрана, настрой зону касания и стиль индикатора.

Для жестов на экране блокировки и исключений включи **Zuwwiks Volume Control** в специальных возможностях Android. Нажми шестерёнку, открой **Исключения для жестов** и отметь нужные приложения. Настройки можно сохранить в файл JSON и восстановить из него.

Root необязателен. На совместимых прошивках он позволяет менять громкость медиа для каждого аудиовыхода, регулировать громкость приложений, которые сейчас воспроизводят звук, и включать беззвучный режим без «Не беспокоить».

<details>
<summary>Другие демо</summary>

<p align="center">
  <img src="docs/screenshots/gestures.webp" alt="Настройки жестов у края экрана" width="200">
  <img src="docs/demos/indicator-styles.gif" alt="Переключение стилей индикатора громкости" width="200">
</p>
<p align="center">
  <img src="docs/demos/gesture-exceptions.gif" alt="Выбор приложений, в которых жесты отключены" width="200">
  <img src="docs/demos/device-volume.gif" alt="Настройка громкости динамика в разделе аудиовыходов" width="200">
</p>

</details>

## Сборка

Установи JDK 17 или 21 и Android SDK 36.

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Лицензия [MIT](LICENSE).
