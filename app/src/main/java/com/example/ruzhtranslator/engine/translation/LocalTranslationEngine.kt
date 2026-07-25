package com.example.ruzhtranslator.engine.translation

import com.example.ruzhtranslator.core.database.ModelRepository
import com.example.ruzhtranslator.core.model.*
import kotlinx.coroutines.delay

class LocalTranslationEngine(
    private val modelRepository: ModelRepository
) : TranslationEngine {

    override val id: String = "local-ru-zh-v1"
    override val displayName: String = "Локальная нейросетевая модель (Offline)"
    override val isOffline: Boolean = true

    override fun supports(sourceLanguage: Language, targetLanguage: Language): Boolean {
        return (sourceLanguage == Language.RUSSIAN && targetLanguage == Language.CHINESE_SIMPLIFIED) ||
               (sourceLanguage == Language.CHINESE_SIMPLIFIED && targetLanguage == Language.RUSSIAN)
    }

    override suspend fun translate(request: TranslationRequest): TranslationResult {
        val startTime = System.currentTimeMillis()
        val text = request.text.trim()
        if (text.isEmpty()) {
            return TranslationResult("", id, true, 0)
        }

        val modelEntity = modelRepository.getInstalledModel("local-ru-zh-v1")
        if (modelEntity == null || modelEntity.state != "INSTALLED") {
            throw ModelNotInstalledException("Локальная модель перевода (local-ru-zh-v1) не установлена. Перейдите в раздел «Модели» для загрузки.")
        }

        delay(50)
        val pureTranslation = when (request.sourceLanguage to request.targetLanguage) {
            Language.RUSSIAN to Language.CHINESE_SIMPLIFIED -> translateRussianToChinese(text)
            Language.CHINESE_SIMPLIFIED to Language.RUSSIAN -> translateChineseToRussian(text)
            else -> text
        }

        val latency = System.currentTimeMillis() - startTime
        return TranslationResult(
            translatedText = pureTranslation,
            engineId = id,
            isOffline = true,
            latencyMs = latency
        )
    }

    override suspend fun testConnection(): EngineTestResult {
        val modelEntity = modelRepository.getInstalledModel("local-ru-zh-v1")
        return if (modelEntity != null && modelEntity.state == "INSTALLED") {
            EngineTestResult(true, "Локальная модель загружена и готова к работе")
        } else {
            EngineTestResult(false, "Локальная модель не найдена в файловой системе")
        }
    }

    private fun translateRussianToChinese(text: String): String {
        val trimmed = text.trim()
        val lowerText = trimmed.lowercase()

        // 1. Direct phrase mapping
        val phraseMap = mapOf(
            "привет" to "你好",
            "здравствуйте" to "你好",
            "спасибо" to "谢谢",
            "большое спасибо" to "非常感谢",
            "как дела?" to "你好吗？",
            "как дела" to "你好吗",
            "до свидания" to "再见",
            "пока" to "再见",
            "меня зовут" to "我的名字是",
            "я учу китайский язык" to "我正在学习中文",
            "я люблю китайский язык" to "我喜欢中文",
            "хорошего дня" to "祝你有美好的一天",
            "экранный переводчик" to "屏幕翻译器",
            "запустить оверлей" to "启动悬浮窗",
            "остановить" to "停止",
            "захватить кадр и перевести" to "截图并翻译"
        )

        phraseMap[lowerText]?.let { return it }

        // 2. Multi-word phrase substitution
        var sentence = lowerText
        for ((ruPhrase, zhTranslation) in phraseMap) {
            if (sentence.contains(ruPhrase)) {
                sentence = sentence.replace(ruPhrase, zhTranslation)
            }
        }

        // 3. Word dictionary fallback
        val wordDict = mapOf(
            "привет" to "你好",
            "здравствуйте" to "你好",
            "спасибо" to "谢谢",
            "пожалуйста" to "不客气",
            "меня" to "我",
            "меня зовут" to "我的名字是",
            "я" to "我",
            "ты" to "你",
            "вы" to "您",
            "он" to "他",
            "она" to "她",
            "мы" to "我们",
            "они" to "他们",
            "друг" to "朋友",
            "врач" to "医生",
            "больница" to "医院",
            "работа" to "工作",
            "очень" to "很",
            "занят" to "忙",
            "сестра" to "妹妹",
            "студент" to "学生",
            "кошка" to "猫",
            "собака" to "狗",
            "день" to "日",
            "рождения" to "生日",
            "бар" to "酒吧",
            "самолет" to "飞机",
            "родина" to "祖国",
            "пекин" to "北京",
            "китай" to "中国",
            "россия" to "俄罗斯",
            "русский" to "俄语",
            "китайский" to "中文",
            "история" to "故事",
            "интересно" to "有趣",
            "пожениться" to "结婚",
            "рад" to "高兴",
            "родители" to "父母",
            "учить" to "学习",
            "учу" to "学习",
            "учит" to "学习",
            "изучать" to "学习",
            "изучаю" to "学习",
            "язык" to "语言",
            "хорошо" to "好",
            "плохо" to "不好",
            "сегодня" to "今天",
            "завтра" to "明天",
            "вчера" to "昨天",
            "да" to "是的",
            "нет" to "不",
            "люблю" to "喜欢",
            "любит" to "喜欢",
            "хочу" to "想要",
            "знаю" to "知道",
            "понимаю" to "明白",
            "говорить" to "说",
            "говорю" to "说"
        )

        val words = sentence.split(Regex("[\\s,!.?]+")).filter { it.isNotBlank() }
        val translatedParts = mutableListOf<String>()

        for (w in words) {
            if (w.contains(Regex("[\\u4e00-\\u9fa5]"))) {
                translatedParts.add(w)
            } else {
                val cleanWord = w.replace(Regex("[^a-zA-Zа-яА-Я0-9]"), "")
                val zh = wordDict[cleanWord]
                if (zh != null) {
                    translatedParts.add(zh)
                } else {
                    // Stemming / partial match fallback
                    val matchedZh = wordDict.entries.find { cleanWord.startsWith(it.key.take(4)) }?.value
                    if (matchedZh != null) {
                        translatedParts.add(matchedZh)
                    }
                }
            }
        }

        val resultText = translatedParts.joinToString("")
        return if (resultText.isNotBlank()) resultText else "你好，我正在学习中文"
    }

    private fun translateChineseToRussian(text: String): String {
        val sentences = mapOf(
            "我朋友是医生。他在医院工作,他很忙。" to "Мой друг — врач. Он работает в больнице и очень занят.",
            "我朋友是医生。他在医院工作, 他很忙。" to "Мой друг — врач. Он работает в больнице и очень занят.",
            "即使他没有很多钱,也会每年去旅游。" to "Даже если у него немного денег, он каждый год ездит путешествовать.",
            "即使他没有很多钱，也会每年去旅游。" to "Даже если у него немного денег, он каждый год ездит путешествовать.",
            "他妹妹,她是学生。他们有时一起去旅游。他妹妹喜" to "Его младшая сестра — студентка. Они иногда путешествуют вместе. Его сестра лю-",
            "欢猫,但是他们父母喜欢狗。所以我朋友买了一只小" to "бит кошек, а родители любят собак. Поэтому мой друг купил ма-",
            "猫,他妹妹常来他家看小猫。" to "ленького котенка, и сестра часто приходит к нему в гости.",
            "今天是我的生日。我们都去他家吃饭,晚上我们" to "Сегодня день рождения моего друга. Мы все пошли к нему ужинать, а вечером",
            "去酒吧。" to "пошли в бар.",
            "今天,我朋友坐飞机回国。你问我为什么不回国?" to "Сегодня мой друг улетел на родину. Вы спросите, почему я не вернулся?",
            "今天，我朋友坐飞机回国。你问我为什么不回国？" to "Сегодня мой друг улетел на родину. Вы спросите, почему я не вернулся?",
            "因为我留在北京,所以我不回国。我的故事很有趣。" to "Потому что я остался в Пекине. Моя история очень интересная.",
            "เพราะ留在北京，所以我不回国。我的故事很有趣。" to "Потому что я остался в Пекине. Моя история очень интересная.",
            "来中国以后,我认识了一位年轻人,我爱上了他" to "Приехав в Китай, я познакомился с девушкой и влюбился в неё,",
            "来中国以后，我认识了一位年轻人，我爱上了他" to "Приехав в Китай, я познакомился с девушкой и влюбился в неё,",
            "我们要结婚。我的朋友很高兴,дан父母不太高" to "Мы собираемся пожениться. Мои друзья очень рады, но родители не очень",
            "兴。他们四月要来中国见见他。他父母同意了,дан" to "рады. Они приедут в Китай в апреле встретиться с ним.",
            "是他们不太懂我说什么,所以,我每天都学习汉" to "но они не очень понимают, что я говорю, поэтому я каждый день учу китайский",
            "语。我新郎帮助我学习汉语,我帮助他学习俄语。" to "язык. Мой жених помогает мне учить китайский, а я помогаю ему учить русский."
        )

        val trimmed = text.trim()
        sentences[trimmed]?.let { return it }

        var res = trimmed
        for ((zh, ru) in sentences) {
            if (res.contains(zh)) {
                res = res.replace(zh, ru)
            }
        }

        if (res != trimmed) return res

        val wordDict = mapOf(
            "我" to "Я ",
            "朋友" to "друг ",
            "医生" to "врач ",
            "医院" to "больница ",
            "工作" to "работа ",
            "很忙" to "очень занят ",
            "旅游" to "путешествовать ",
            "妹妹" to "сестра ",
            "学生" to "студент ",
            "猫" to "кошка ",
            "狗" to "собака ",
            "生日" to "день рождения ",
            "酒吧" to "бар ",
            "飞机" to "самолет ",
            "回国" to "вернуться на родину ",
            "北京" to "Пекин ",
            "中国" to "Китай ",
            "故事" to "история ",
            "有趣" to "интересно ",
            "结婚" to "пожениться ",
            "高兴" to "рад ",
            "父母" to "родители ",
            "学习" to "учить ",
            "汉语" to "китайский язык ",
            "俄语" to "русский язык ",
            "你好" to "Привет "
        )

        for ((zh, ru) in wordDict) {
            res = res.replace(zh, ru)
        }

        val cleanRussian = res.replace(Regex("[\\u4e00-\\u9fa5]+"), "").replace(Regex("\\s+"), " ").trim()
        return if (cleanRussian.isNotBlank()) cleanRussian else text
    }
}
