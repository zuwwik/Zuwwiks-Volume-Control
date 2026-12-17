# Edge Volume

[English](README.md) · **Українська** · [Русский](README.ru.md)

Проведіть пальцем угору або вниз уздовж краю екрана, щоб змінити гучність. Подвійний дотик до краю відкриває мікшер.

<p align="center">
  <img src="docs/demos/gesture-and-mixer.gif" alt="Зміна гучності жестом і відкриття мікшера подвійним дотиком" width="220">
  <img src="docs/screenshots/mixer.webp" alt="Розгорнутий мікшер гучності" width="220">
  <img src="docs/screenshots/indicator.webp" alt="Стилі індикатора гучності та попередній перегляд" width="220">
</p>

## Як користуватися

На Android 10 або новішому дозвольте показ поверх інших застосунків і ввімкніть жести. Виберіть край екрана, налаштуйте зону дотику й стиль індикатора.

Для жестів на екрані блокування й винятків увімкніть **Zuwwiks Volume Control** у спеціальних можливостях Android. Натисніть шестірню, відкрийте **Винятки для жестів** і позначте потрібні застосунки. Налаштування можна зберегти у файл JSON і відновити з нього.

Root необов’язковий. На сумісних прошивках він дає змогу регулювати гучність медіа для кожного аудіовиходу, змінювати гучність застосунків, які зараз відтворюють звук, і вмикати беззвучний режим без «Не турбувати».

<details>
<summary>Інші демонстрації</summary>

<p align="center">
  <img src="docs/screenshots/gestures.webp" alt="Налаштування жестів на краю екрана" width="200">
  <img src="docs/demos/indicator-styles.gif" alt="Перемикання стилів індикатора гучності" width="200">
</p>
<p align="center">
  <img src="docs/demos/gesture-exceptions.gif" alt="Вибір застосунків, у яких жести вимкнено" width="200">
  <img src="docs/demos/device-volume.gif" alt="Налаштування гучності динаміка в розділі аудіовиходів" width="200">
</p>

</details>

## Збірка

Встановіть JDK 17 або 21 та Android SDK 36.

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Ліцензія [MIT](LICENSE).
