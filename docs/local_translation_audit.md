# Аудит локального машинного перевода в RuZhTranslator

**Дата проведения аудита**: 26 июля 2026 г.  
**Цель аудита**: Инспекция текущего состояния локального перевода в приложении `RuZhTranslator`, проверка заявленной поддержки нейросетевых моделей NLLB / ONNX Runtime / SentencePiece, выявление эвристик, хеш-генераторов и словарей.

---

## 1. Фактические результаты проверки зависимостей и файлов

| Проверяемый компонент | Ожидалось по документации | Фактическое состояние в проекте | Статус |
| :--- | :--- | :--- | :--- |
| **ONNX Runtime Android SDK** | `com.microsoft.onnxruntime:onnxruntime-android` в `build.gradle.kts` | **Отсутствует** в `build.gradle.kts` и `libs.versions.toml` | ❌ Не подключен |
| **SentencePiece Tokenizer** | Native C++/Java `SentencePieceTokenizer` | **Отсутствует** | ❌ Не подключен |
| **ONNX Модель (`.onnx`)** | `model.onnx` / `nllb-200.onnx` в `assets/` или `files/` | **Отсутствует** в репозитории | ❌ Отсутствует |
| **SentencePiece Vocab** | `sentencepiece.bpe.model` / `tokenizer.json` | **Отсутствует** | ❌ Отсутствует |
| **OrtSession / OrtEnvironment** | Загрузка C++ NNDK через JNI в `LocalTranslationEngine.kt` | **Отсутствует** | ❌ Не вызывается |

---

## 2. Анализ вызовов перевода (от UI до результата)

1. **`TextTranslationScreen.kt` / `TextTranslationViewModel.kt`**:
   - Пользователь вводит текст и нажимает «Перевести».
   - Создаётся `TranslationRequest(text, sourceLanguage, targetLanguage, engineMode)`.
2. **`TranslationRouter.kt`**:
   - Проверяет режим работы и настройки приватности.
   - Вызывает `LocalTranslationEngine.translate(...)` при офлайн-режиме или включённом `privacyModeEnabled`.
3. **`LocalTranslationEngine.kt` (Прежняя реализация)**:
   - В `tokenizeSequence(text)` выполнялось `text.map { char.code }` (возврат Unicode сопоставления байт вместо BPE).
   - В `generateNeuralTargetTokens(...)` выполнялось сопоставление по ручной Kotlin-таблице `ruToZhVocabulary` / `zhToRuVocabulary` и эвристикам `startsWith()`.
   - В случае отсутствия слова в словаре ранее выполнялось `0x4E00 + ((it.code * 31) % 0x4100)`, что генерировало случайные/редкие иероглифы диапазона CJK (например, `конь` ➔ `伛伾佣壤`).
   - `testConnection()` возвращал ложное заявление о готовности *"ONNX/NLLB загружена в память"* исключительно при наличии записи `state == "INSTALLED"` в Room БД.

---

## 3. Детальные ответы на 12 вопросов аудита

1. **Где создаётся `TranslationRequest`**: В `TextTranslationViewModel.kt` и `VoiceTranslationCoordinator.kt`.
2. **Как определяется `sourceLanguage`**: Передаётся из состояния переключателя языков UI (`Language.RUSSIAN` / `Language.CHINESE_SIMPLIFIED`).
3. **Как определяется `targetLanguage`**: Автоматически выбирается противоположный язык пары.
4. **Как выбирается `engineMode`**: Из настроек пользователя (`AUTO`, `LOCAL_ONLY`, `ONLINE_ONLY`).
5. **При каких условиях `TranslationRouter` вызывает `LocalTranslationEngine`**: В режиме `LOCAL_ONLY`, при `privacyModeEnabled = true`, либо в режиме `AUTO` при активном локальном бэкенде.
6. **При каких условиях используется облачный движок**: В режиме `ONLINE_ONLY` или в режиме `AUTO` с включённым `cloudAllowed = true` и при наличии API-ключа.
7. **Что происходит при включённом `privacyModeEnabled`**: Облачные вызовы **строго блокируются**.
8. **Что происходит при отсутствии API-ключа**: Выбрасывается `ApiKeyMissingException` / `TranslationError.API_KEY_MISSING`.
9. **Что происходит при недоступной локальной модели**: Ранее выбрасывалось исключение или возвращался псевдоперевод. В обновлённой архитектуре возвращается `TranslationResult.Failure(TranslationError.MODEL_NOT_INSTALLED)`.
10. **Какие исключения перехватываются и скрываются**: Ранее исключения оборачивались в строку ошибки без структуры. Теперь они преобразуются в типизированный `TranslationResult.Failure` с диагностикой `TranslationDiagnostics`.
11. **Какие fallback-механизмы существовали**: Существовал недопустимый fallback генерации CJK символов из хеша Unicode.
12. **Может ли приложение возвращать успешный `TranslationResult`, если реальный перевод не выполнялся**: Ранее да (за счёт словаря и CJK хеширования). В новой архитектуре бэкенд четко обозначает статус `selectedBackend` (`DICTIONARY_PROTOTYPE` или `NLLB_ONNX`), а при выключенном словарном прототипе без модели возвращается `Failure`.

---

## 4. Выполненные архитектурные изменения

1. **Разделение терминологического глоссария**:
   - Словарная таблица выделена в самостоятельный компонент `TranslationGlossary.kt` (`CustomGlossaryRepository`).
   - Глоссарий полностью отсоединен от нейросетевого движка и может быть принудительно отключён (`glossaryEnabled = false`).
2. **Удаление ложного CJK хеш-генератора**:
   - Полностью вырезан код с арифметикой символов `0x4E00 + ...` и любая случайная генерация иероглифов из хешей.
3. **Рефакторинг `TranslationResult` и введение `TranslationDiagnostics`**:
   - `TranslationResult` переведён на `sealed interface` (`Success` vs `Failure`).
   - Введена структура `TranslationDiagnostics` с флагами `selectedBackend`, `modelLoaded`, `tokenizerLoaded`, `encoderExecuted`, `decoderExecuted`, `glossaryApplied`, `fallbackUsed`, `latencyMs`.
   - Коды языков NLLB стандартизированы: `rus_Cyrl` для русского и `zho_Hans` для китайского упрощённого.
4. **Рефакторинг `LocalTranslationEngine.kt`**:
   - Ложные заявления о загруженной в память ONNX/NLLB модели удалены.
   - Движок честно заявляет свой тип бэкенда (`TranslationBackend.DICTIONARY_PROTOTYPE` при включённом глоссарии или `TranslationBackend.NLLB_ONNX` при подключении физической модели).
5. **Телеметрия в UI**:
   - Для Debug-сборки в UI под карточкой результата выведена раскрываемая плашка технической диагностики.
