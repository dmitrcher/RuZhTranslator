# Архитектура локального машинного перевода RuZhTranslator

## 1. Компоненты системы

```text
TextTranslationScreen / DialogueTranslationScreen
                       ↓
         TextTranslationViewModel
                       ↓
               TranslationRouter
             /                  \
   LocalTranslationEngine   OpenAiCompatibleTranslationEngine
        /           \
  NLLB ONNX    TranslationGlossary
  (Model)       (Terminology)
```

### Обязательные компоненты (Mandatory)
1. **`TranslationRouter`**: Маршрутизация запросов с соблюдением `EngineMode` и `privacyModeEnabled`.
2. **`LocalTranslationEngine`**: Офлайн-движок перевода с честной диагностикой `selectedBackend`.
3. **`TranslationResult`**: `sealed interface` (`Success` vs `Failure`) с типизированными ошибками `TranslationError` и метаданными `TranslationDiagnostics`.

### Необязательные компоненты (Optional)
1. **`TranslationGlossary`**: Пользовательский терминологический словарь (`DefaultTranslationGlossary`). Полностью отсоединён от NLLB нейросети.
2. **`OpenAiCompatibleTranslationEngine`**: Облачный резервный движок.

### Запрещённые паттерны (Forbidden Patterns)
- ❌ Преобразование `hashCode()` или байтовых кодов исходной строки в символы Unicode CJK (`0x4E00 + ...`).
- ❌ Генерация случайных псевдо-иероглифов из хешей или нерелевантных диапазонов CJK.
- ❌ Выдача маскирующих ложных сообщений о готовности ONNX/NLLB модели при её физическом отсутствии.
- ❌ Пропуск онлайн-фоллбека при включённом режиме приватности (`privacyModeEnabled`).

---

## 2. Коды языков NLLB

| Язык в приложении | Код в UI | Стандартный NLLB-200 код |
| :--- | :--- | :--- |
| **Русский** | `ru` / `RUSSIAN` | `rus_Cyrl` |
| **Упрощённый китайский** | `zh` / `CHINESE_SIMPLIFIED` | `zho_Hans` |
| **Традиционный китайский** | `zh-TW` / `CHINESE_TRADITIONAL` | `zho_Hant` |
