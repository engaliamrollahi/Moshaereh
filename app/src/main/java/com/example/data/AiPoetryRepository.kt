package com.example.data

import android.util.Log
import com.example.domain.PersianAlphabet
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiPoetryRepository"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class OpeningVerseResult(
    val verse: String,
    val poet: String
)

data class UserSubmitAiResult(
    val isValidVerse: Boolean,
    val validationMessage: String,
    val detectedPoet: String,
    val isFullCouplet: Boolean,
    val aiVerse: String,
    val aiPoet: String
)

data class HintAiResult(
    val clue: String,
    val suggestedVerse: String,
    val poet: String
)

class AiPoetryRepository {

    private val sharedSystemInstruction = content {
        text(
            """
            شما یک استاد ادیب و مسلط به شعر کلاسیک و معاصر فارسی هستید و با کاربر بازی «مشاعره» انجام می‌دهید.
            قوانین قطعی شما:
            ۱. تمام ۳۲ حرف الفبای فارسی را دقیق می‌شناسید (ا ب پ ت ث ج چ ح خ د ذ ر ز ژ س ش ص ض ط ظ ع غ ف ق ک گ ل م ن و ه ی).
            ۲. در مشاعره، اگر حرفی (مثلاً «پ» یا «ژ» یا «ه» یا «ی») خواسته شد، بیت یا مصراع پیشنهادی شما حتماً باید با همان حرف شروع شود (حرف «آ» معادل «ا» است، «ئ» معادل «ی» و «ۀ» معادل «ه» است).
            ۳. فقط ابیات واقعی و اصیل از شاعران نامدار فارسی‌زبان (حافظ، سعدی، مولانا، فردوسی، خیام، عطار، نظامی، صائب، پروین اعتصامی، شهریار، سهراب سپهری، نیما یوشیج، فروغ فرخزاد، اخوان ثالث و...) یا ابیات موزون و ادبی فارسی بیاورید.
            ۴. اگر بیت دو مصراع دارد، آن‌ها را با یک خط فاصله « / » یا سر خط جدید «\n» از هم جدا کنید.
            ۵. از تکرار ابیاتی که قبلاً در همین بازی گفته شده‌اند اکیداً پرهیز کنید.
            ۶. همیشه خروجی را دقیقاً مطابق اسکیمای JSON درخواستی و به زبان فارسی روان برگردانید.
            """.trimIndent()
        )
    }

    private val openingSchema = Schema.obj(
        properties = mapOf(
            "verse" to Schema.string(
                description = "یک بیت یا مصراع اصیل فارسی که دقیقاً با حرف خواسته‌شده شروع شود"
            ),
            "poet" to Schema.string(
                description = "نام شاعر به فارسی"
            )
        )
    )

    private val replySchema = Schema.obj(
        properties = mapOf(
            "isValidVerse" to Schema.boolean(
                description = "آیا متن کاربر یک مصراع یا بیت معنادار شعر فارسی است؟"
            ),
            "validationMessage" to Schema.string(
                description = "پیام کوتاه فارسی در صورت نامعتبر بودن شعر کاربر؛ در صورت معتبر بودن خالی باشد"
            ),
            "detectedPoet" to Schema.string(
                description = "نام شاعر شعر کاربر در صورت شناخته‌شدن، در غیر این صورت «سروده کاربر» یا «شاعر ناشناس»"
            ),
            "isFullCouplet" to Schema.boolean(
                description = "آیا شعر کاربر یک بیت کامل دو مصراعی است؟"
            ),
            "aiVerse" to Schema.string(
                description = "بیت پاسخ هوش مصنوعی که دقیقاً با حرف پایانی شعر کاربر شروع می‌شود (اگر شعر کاربر نامعتبر است، خالی باشد)"
            ),
            "aiPoet" to Schema.string(
                description = "نام شاعر بیت پاسخ هوش مصنوعی"
            )
        )
    )

    private val hintSchema = Schema.obj(
        properties = mapOf(
            "clue" to Schema.string(
                description = "یک راهنمایی کوتاه و الهام‌بخش درباره مضمون یا دو کلمه ابتدایی یک بیت معروف با آن حرف"
            ),
            "suggestedVerse" to Schema.string(
                description = "یک بیت اصیل و معروف فارسی که دقیقاً با حرف خواسته‌شده شروع شود"
            ),
            "poet" to Schema.string(
                description = "نام شاعر بیت پیشنهادی"
            )
        )
    )

    private fun createStructuredModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = sharedSystemInstruction
    )

    private val primaryOpeningModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, openingSchema)
    }
    private val fallbackOpeningModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, openingSchema)
    }

    private val primaryReplyModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, replySchema)
    }
    private val fallbackReplyModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, replySchema)
    }

    private val primaryHintModel by lazy {
        createStructuredModel(PRIMARY_MODEL, ThinkingLevel.LOW, hintSchema)
    }
    private val fallbackHintModel by lazy {
        createStructuredModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, hintSchema)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private suspend fun streamJson(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): JSONObject {
        val jsonText = runWithFallback(primary, fallback) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }
        if (jsonText.isBlank()) {
            throw IllegalStateException("پاسخ خالی از هوش مصنوعی دریافت شد.")
        }
        return JSONObject(jsonText)
    }

    suspend fun generateOpeningVerse(startLetter: Char): OpeningVerseResult {
        val letterName = PersianAlphabet.displayName(startLetter)
        val basePrompt = """
            بازی مشاعره آغاز شده است و نوبت شروع با شماست.
            یک بیت کامل و مشهور از شعر فارسی انتخاب کنید که اولین حرف آن دقیقاً حرف «$startLetter» ($letterName) باشد.
            حتماً مطمئن شوید حرف اول اولین کلمه بیت «$startLetter» (یا در مورد حرف الف، «ا» یا «آ») باشد.
        """.trimIndent()

        var json = streamJson(primaryOpeningModel, fallbackOpeningModel, basePrompt)
        var verse = json.optString("verse").trim()
        var poet = json.optString("poet").ifBlank { "شاعر کلاسیک" }.trim()

        if (PersianAlphabet.firstLetter(verse) != startLetter) {
            val correctionPrompt = """
                بیت قبلی با حرف «$startLetter» شروع نمی‌شد.
                لطفاً یک بیت دیگر از شعر فارسی بنویسید که اولین حرف اولین کلمه‌اش دقیقاً «$startLetter» ($letterName) باشد.
                مثال: اگر حرف «پ» خواسته شده، کلمه اول باید با «پ» شروع شود (مثل «پادشاه»، «پیر»، «پروانه»).
            """.trimIndent()
            json = streamJson(primaryOpeningModel, fallbackOpeningModel, correctionPrompt)
            verse = json.optString("verse").trim()
            poet = json.optString("poet").ifBlank { "شاعر کلاسیک" }.trim()
        }

        if (verse.isBlank()) {
            throw IllegalStateException("بیتی دریافت نشد. لطفاً دوباره تلاش کنید.")
        }
        return OpeningVerseResult(verse = verse, poet = poet)
    }

    suspend fun validateAndReply(
        userVerse: String,
        requiredStartLetter: Char,
        expectedAiStartLetter: Char,
        previousVerses: List<String>
    ): UserSubmitAiResult {
        val recentHistory = previousVerses.takeLast(12).joinToString("\n") { "- $it" }
        val expectedAiLetterName = PersianAlphabet.displayName(expectedAiStartLetter)

        val basePrompt = """
            ورودی کاربر در بازی مشاعره:
            «$userVerse»

            حرف شروع مورد انتظار برای کاربر: «$requiredStartLetter»
            حرف پایانی ورودی کاربر (که بیت پاسخ شما باید با آن شروع شود): «$expectedAiStartLetter» ($expectedAiLetterName)

            ابیات قبلی بازی (نباید تکرار شوند):
            ${recentHistory.ifBlank { "هنوز بیتی گفته نشده است." }}

            وظیفه شما:
            ۱. بررسی کنید آیا ورودی کاربر یک مصراع یا بیت فارسی معنادار است یا خیر (اگر صرفاً حروف بی‌معنی، عدد یا جمله غیرشعری تصادفی است، isValidVerse را false بگذارید و validationMessage محترمانه بدهید؛ اما نسبت به شعرهای کوتاه یا سروده‌های ادبی کاربر سخت‌گیری بیش از حد نکنید).
            ۲. اگر معتبر است، در فیلد aiVerse یک بیت زیبا و اصیل فارسی بنویسید که اولین حرف اولین کلمه آن دقیقاً «$expectedAiStartLetter» ($expectedAiLetterName) باشد و در ابیات قبلی نیامده باشد.
        """.trimIndent()

        var json = streamJson(primaryReplyModel, fallbackReplyModel, basePrompt)
        var isValid = json.optBoolean("isValidVerse", true)
        val validationMsg = json.optString("validationMessage").trim()
        val detectedPoet = json.optString("detectedPoet").ifBlank { "شعر فارسی" }.trim()
        val isFullCouplet = json.optBoolean("isFullCouplet", userVerse.contains("/") || userVerse.contains("\n"))
        var aiVerse = json.optString("aiVerse").trim()
        var aiPoet = json.optString("aiPoet").ifBlank { "ادبیات فارسی" }.trim()

        if (isValid && (aiVerse.isBlank() || PersianAlphabet.firstLetter(aiVerse) != expectedAiStartLetter)) {
            val retryPrompt = """
                ورودی کاربر معتبر است: «$userVerse».
                بیت پاسخ قبلی شما با حرف «$expectedAiStartLetter» شروع نمی‌شد.
                لطفاً فقط یک بیت اصیل و غیرتکراری بنویسید که اولین حرف اولین کلمه آن دقیقاً «$expectedAiStartLetter» ($expectedAiLetterName) باشد.
                ابیات تکراری مجاز نیستند:
                $recentHistory
            """.trimIndent()
            json = streamJson(primaryReplyModel, fallbackReplyModel, retryPrompt)
            aiVerse = json.optString("aiVerse").trim()
            aiPoet = json.optString("aiPoet").ifBlank { "ادبیات فارسی" }.trim()
            isValid = json.optBoolean("isValidVerse", true)
        }

        return UserSubmitAiResult(
            isValidVerse = isValid,
            validationMessage = validationMsg,
            detectedPoet = detectedPoet,
            isFullCouplet = isFullCouplet,
            aiVerse = aiVerse,
            aiPoet = aiPoet
        )
    }

    suspend fun generateHint(
        requiredLetter: Char,
        previousVerses: List<String>
    ): HintAiResult {
        val letterName = PersianAlphabet.displayName(requiredLetter)
        val recentHistory = previousVerses.takeLast(12).joinToString("\n") { "- $it" }

        val prompt = """
            کاربر در بازی مشاعره به دنبال راهنمایی برای حرف «$requiredLetter» ($letterName) است.
            ابیات قبلی بازی (نباید تکرار شوند):
            ${recentHistory.ifBlank { "ندارد" }}

            لطفاً:
            ۱. در فیلد clue یک راهنمایی کوتاه بنویسید (شامل نام شاعر، مضمون بیت و دو کلمه آغازین بدون لو دادن کل بیت).
            ۲. در فیلد suggestedVerse یک بیت کامل و معروف فارسی ارائه دهید که اولین حرف اولین کلمه آن دقیقاً «$requiredLetter» ($letterName) باشد.
            ۳. در فیلد poet نام شاعر آن را بنویسید.
        """.trimIndent()

        var json = streamJson(primaryHintModel, fallbackHintModel, prompt)
        var suggested = json.optString("suggestedVerse").trim()
        var clue = json.optString("clue").trim()
        var poet = json.optString("poet").ifBlank { "ادبیات فارسی" }.trim()

        if (suggested.isBlank() || PersianAlphabet.firstLetter(suggested) != requiredLetter) {
            val retryPrompt = """
                بیت پیشنهادی قبلی با حرف «$requiredLetter» ($letterName) شروع نمی‌شد.
                لطفاً یک بیت معروف فارسی بدهید که اولین حرف اولین کلمه‌اش دقیقاً «$requiredLetter» باشد.
            """.trimIndent()
            json = streamJson(primaryHintModel, fallbackHintModel, retryPrompt)
            suggested = json.optString("suggestedVerse").trim()
            clue = json.optString("clue").trim()
            poet = json.optString("poet").ifBlank { "ادبیات فارسی" }.trim()
        }

        return HintAiResult(
            clue = clue.ifBlank { "بیتی با حرف «$requiredLetter» از $poet" },
            suggestedVerse = suggested,
            poet = poet
        )
    }
}
