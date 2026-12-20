package com.teamtokito.tokito.services

/** Turns raw model output into the reply the user reads: no template tokens, no stray escapes. */
object ChatOutputCleaner {

    fun clean(raw: String): String = unwrapSnippet(raw)
        .replace(Regex("(?s)<\\|channel>.*?<channel\\|>"), "") // Gemma 4 thinking block
        .substringBefore("<turn|>")
        .substringBefore("\nQ:")
        .substringBefore("\nUser:")
        .substringBefore("<end_of_turn>")
        .substringBefore("<|im_end|>")
        .substringBefore("<|endoftext|>")
        .substringBefore("<|eot_id|>")
        .replace("<|im_start|>assistant", "")
        .replace("<|im_start|>", "")
        .replace("<start_of_turn>model", "")
        .replace("<eos>", "")
        .removePrefix("A:")
        .removePrefix("Assistant:")
        .replace(Regex("</?(python|s|assistant|user|system)>"), "")
        .trim()
        .trim('"')
        .trim()

    /**
     * Small models sometimes answer plain chat as code, or write newlines as the two characters \n.
     * A reply that is only a code block printing one sentence becomes that sentence; literal \n and \t
     * escapes become real whitespace when the text has no real newline.
     */
    private fun unwrapSnippet(raw: String): String {
        var s = raw
        if ('\n' !in s && "\\n" in s) s = s.replace("\\n", "\n").replace("\\t", "\t")
        val printed = Regex("(?s)^\\s*`{2,3}\\s*(?:py|python)?\\s*\\n?\\s*print\\(\\s*([\"'])(.*?)\\1\\s*\\)\\s*\\n?\\s*`{0,3}.*$").find(s)
        return printed?.groupValues?.get(2) ?: s
    }
}
