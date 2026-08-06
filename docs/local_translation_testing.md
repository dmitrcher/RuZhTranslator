# Руководство по тестированию локального перевода

## 1. Юнит-тесты (`:app:testDebugUnitTest`)

Запуск всех модульных тестов:
```bash
./gradlew :app:testDebugUnitTest
```

Состав проверок:
- **`LocalTranslationEngineTest`**:
  - `tokenizer_mapsNllbLanguageCodes`: Валидация NLLB кодировок (`rus_Cyrl` / `zho_Hans`).
  - `nllbTranslationWorksWithEmptyGlossary_returnsTypedFailureWhenModelMissing`: Гарантирует, что отключение глоссария при отсутствии файлов возвращает четкую ошибку `MODEL_NOT_INSTALLED` вместо генерации CJK хеш-иероглифов.
  - `translate_russianNounHorse_usesGlossaryPrototypeWhenModelMissing`: Проверка словарного прототипа.
  - `roundTrip_russianToChineseToRussian_preservesSemanticMeaning`: Валидация прямого и обратного перевода.
- **`TranslationRouterTest`**:
  - Проверка маршрутизации и соблюдения режима приватности.

## 2. Инструментальные тесты на устройстве (`:app:connectedAndroidTest`)

Запуск тестов непосредственно в среде Android на подключенном смартфоне:
```bash
./gradlew :app:connectedAndroidTest
```
