package com.nigei.chessanalyzer.classify

enum class Classification(
    val glyph: String,
    val description: String
) {
    BRILLIANT("!", "Brilliant"),
    GREAT("!!", "Great"),
    BEST("★", "Best"),
    EXCELLENT("👍", "Excellent"),
    GOOD("✓", "Good"),
    BOOK("📖", "Book"),
    TRICKY("!?", "Tricky"),
    INACCURACY("?!", "Inaccuracy"),
    MISTAKE("?", "Mistake"),
    MISS("✕", "Miss"),
    BLUNDER("??", "Blunder")
}
