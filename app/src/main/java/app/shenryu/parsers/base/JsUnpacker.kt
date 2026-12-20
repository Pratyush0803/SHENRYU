package app.shenryu.parsers.base

import java.util.regex.Pattern
import kotlin.math.pow

class JsUnpacker(private val packedJs: String?) {

    fun detect(): Boolean {
        val js = packedJs?.replace(" ", "") ?: return false
        val p = Pattern.compile("eval\\(function\\(p,a,c,k,e,[rd]")
        return p.matcher(js).find()
    }

    fun unpack(): String? {
        val js = packedJs ?: return null
        return runCatching {
            var p = Pattern.compile("""\}\s*\('(.*)',\s*(.*?),\s*(\d+),\s*'(.*?)'\.split\('\|'\)""", Pattern.DOTALL)
            var m = p.matcher(js)
            if (!m.find() || m.groupCount() != 4) return null

            val payload = m.group(1)?.replace("\\'", "'") ?: return null
            val tabs = m.group(4)?.split("\\|".toRegex())?.toTypedArray() ?: return null
            val radix = m.group(2)?.toIntOrNull() ?: 36
            val count = m.group(3)?.toIntOrNull() ?: 0
            if (tabs.size != count) return null

            val un = Unbase(radix)
            p = Pattern.compile("\\b\\w+\\b")
            m = p.matcher(payload)
            val decoded = StringBuilder(payload)
            var replaceOffset = 0
            while (m.find()) {
                val word = m.group(0) ?: continue
                val x = un.unbase(word)
                val value = if (x in tabs.indices) tabs[x] else null
                if (!value.isNullOrEmpty()) {
                    decoded.replace(m.start() + replaceOffset, m.end() + replaceOffset, value)
                    replaceOffset += value.length - word.length
                }
            }
            decoded.toString()
        }.getOrNull()
    }

    private class Unbase(private val radix: Int) {
        private val a62 = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        private val a95 =
            " !\"#$%&\\'()*+,-./0123456789:;<=>?@ABCDEFGHIJKLMNOPQRSTUVWXYZ[\\\\]^_`abcdefghijklmnopqrstuvwxyz{|}~"
        private var alphabet: String? = null
        private var dictionary: HashMap<String, Int>? = null

        init {
            if (radix > 36) {
                alphabet = when {
                    radix < 62 -> a62.substring(0, radix)
                    radix == 62 -> a62
                    radix in 63..94 -> a95.substring(0, radix)
                    else -> a95
                }
                dictionary = HashMap<String, Int>(95).apply {
                    val alpha = alphabet!!
                    for (i in alpha.indices) {
                        put(alpha.substring(i, i + 1), i)
                    }
                }
            }
        }

        fun unbase(str: String): Int {
            if (alphabet == null) return str.toInt(radix)
            var ret = 0
            val reversed = str.reversed()
            for (i in reversed.indices) {
                val weight = dictionary?.get(reversed.substring(i, i + 1)) ?: 0
                ret += (radix.toDouble().pow(i.toDouble()) * weight).toInt()
            }
            return ret
        }
    }
}
