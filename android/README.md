# AnimeMars (Android)

Kotlin, Jetpack Compose, MVVM, Retrofit/OkHttp, Room, DataStore, Coil, Media3. minSdk 26.

## Модули
- `core` — интерфейс `AnimeSource`, объединение тайтлов, изоляция ошибок (`Aggregator`)
- `source-anilibria`, `source-animevost`, `source-kodik` — по модулю на источник
- `app` — интерфейс, плееры, аккаунты, избранное, история, оформление

Новый источник: реализовать `AnimeSource` в новом модуле и добавить его в `SourceRegistry`.

## Сборка
Нужны JDK 17, Android SDK 35 и Gradle 8.11.

    gradle assembleRelease                  # APK в app/build/outputs/apk/release
    LIVE=1 gradle test                      # проверки, включая живые API

## Подпись
Ключ лежит в `keystore/`. Сохраните эту папку: без неё новую версию нельзя установить
поверх старой. Не публикуйте её.
