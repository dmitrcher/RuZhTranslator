# Спецификация файлов локальной модели NLLB ONNX

Для полноценной офлайн-работы трансформерной модели NLLB-200 в приложении `RuZhTranslator` необходимы следующие физические файлы моделей:

## 1. Структура файлов пакета `local-ru-zh-v1`

| Имя файла | Тип | Назначение |
| :--- | :--- | :--- |
| `nllb200_encoder.onnx` | ONNX Model | Encoder трансформера NLLB-200 (`rus_Cyrl` / `zho_Hans`) |
| `nllb200_decoder.onnx` | ONNX Model | Autoregressive Decoder трансформера NLLB-200 |
| `sentencepiece.bpe.model` | Binary Vocab | BPE-токенизатор токенов и подслов NLLB |
| `tokenizer.json` | JSON Config | Конфигурация специальной символики и языковых токенов |

## 2. Состояния модели (`ModelInstallState`)

1. **`NOT_INSTALLED`**: Запись о модели отсутствует в Room БД и на диске.
2. **`DOWNLOADING`**: Идёт фоновая загрузка весов ONNX.
3. **`VERIFYING`**: Проверка контрольной суммы SHA-256 файлов.
4. **`READY`**: Файлы подтверждены, проверены через ONNX Runtime session, модель готова к переводу.
5. **`CORRUPTED`**: Ошибка контрольной суммы или повреждён файл модели.
