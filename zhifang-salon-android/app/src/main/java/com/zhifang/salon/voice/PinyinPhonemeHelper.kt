package com.zhifang.salon.voice

import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType

/**
 * 1. 将任意中文唤醒词（如“小芳小芳”、“你好志芳”）转为 Sherpa-ONNX WenetSpeech KWS 所需的“声母 + 带调韵母”音素格式
 * 2. 提供无声调拼音串，用于会员姓名的同音字容错匹配（如语音识别为“张威”可命中“张伟”）
 */
object PinyinPhonemeHelper {
    private val initials = listOf(
        "zh", "ch", "sh",
        "b", "p", "m", "f", "d", "t", "n", "l",
        "g", "k", "h", "j", "q", "x", "r", "z", "c", "s", "y", "w"
    )

    private val toneNumberFormat = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITH_TONE_NUMBER
        vCharType = HanyuPinyinVCharType.WITH_V
    }

    private val plainFormat = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITHOUT_TONE
        vCharType = HanyuPinyinVCharType.WITH_V
    }

    private val toneMap = mapOf(
        'a' to charArrayOf('a', 'ā', 'á', 'ǎ', 'à', 'a'),
        'o' to charArrayOf('o', 'ō', 'ó', 'ǒ', 'ò', 'o'),
        'e' to charArrayOf('e', 'ē', 'é', 'ě', 'è', 'e'),
        'i' to charArrayOf('i', 'ī', 'í', 'ǐ', 'ì', 'i'),
        'u' to charArrayOf('u', 'ū', 'ú', 'ǔ', 'ù', 'u'),
        'ü' to charArrayOf('ü', 'ǖ', 'ǘ', 'ǚ', 'ǜ', 'ü')
    )

    /** 将数字标调拼音（如 xiao3、fang1、nv3）转为带声调韵母并拆分声母韵母 */
    internal fun applyToneMark(numberedPy: String): String {
        val toneChar = numberedPy.lastOrNull()
        val tone = if (toneChar != null && toneChar in '1'..'5') toneChar - '0' else 5
        val base = (if (toneChar != null && toneChar in '1'..'5') numberedPy.dropLast(1) else numberedPy)
            .replace("u:", "ü")
            .replace('v', 'ü')
        if (tone == 5) return base

        // 汉语拼音标准标调优先级：a > o > e > (iu/ui 标后者) > i/u/ü
        val targetIndex = when {
            base.contains('a') -> base.indexOf('a')
            base.contains('o') -> base.indexOf('o')
            base.contains('e') -> base.indexOf('e')
            base.contains("iu") -> base.indexOf('u')
            base.contains("ui") -> base.indexOf('i')
            base.contains('i') -> base.indexOf('i')
            base.contains('u') -> base.indexOf('u')
            base.contains('ü') -> base.indexOf('ü')
            else -> -1
        }
        if (targetIndex < 0) return base
        val vowel = base[targetIndex]
        val marked = toneMap[vowel]?.getOrNull(tone) ?: vowel
        return base.substring(0, targetIndex) + marked + base.substring(targetIndex + 1)
    }

    /** 生成 Sherpa-ONNX keywords.txt 的一行，如：`x iǎo f āng x iǎo f āng @小芳小芳` */
    fun toKwsKeywordLine(chinesePhrase: String): String {
        val clean = chinesePhrase.trim().replace(" ", "")
        if (clean.isEmpty()) return "x iǎo f āng x iǎo f āng @小芳小芳"

        val tokens = mutableListOf<String>()
        for (ch in clean) {
            val arr = runCatching { PinyinHelper.toHanyuPinyinStringArray(ch, toneNumberFormat) }.getOrNull()
            val numbered = arr?.firstOrNull() ?: continue
            val markedPy = applyToneMark(numbered)
            val matchedInitial = initials.firstOrNull { markedPy.startsWith(it) }
            if (matchedInitial != null && markedPy.length > matchedInitial.length) {
                tokens += matchedInitial
                tokens += markedPy.substring(matchedInitial.length)
            } else {
                tokens += markedPy
            }
        }
        return if (tokens.isEmpty()) {
            "x iǎo f āng x iǎo f āng @小芳小芳"
        } else {
            "${tokens.joinToString(" ")} @$clean"
        }
    }

    /** 将字符串转为无声调连续拼音（用于同音字模糊匹配会员姓名） */
    fun toPlainPinyin(text: String): String {
        val sb = StringBuilder()
        for (ch in text.trim()) {
            if (ch in '\u4e00'..'\u9fff') {
                val py = runCatching { PinyinHelper.toHanyuPinyinStringArray(ch, plainFormat)?.firstOrNull() }.getOrNull()
                sb.append(py ?: ch)
            } else if (ch.isLetterOrDigit()) {
                sb.append(ch.lowercaseChar())
            }
        }
        return sb.toString()
    }
}
