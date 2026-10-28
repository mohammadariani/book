package com.kian.workbook

/** Page map of the workbook (1-based PDF pages). */
object BookData {
    const val ANSWER_KEY = 424
    const val TRANSCRIPTS = 473
    const val PODCASTS = 484
    const val LESSONS_END = 423

    // index 0 unused; lessonStart[n] = first page of lesson n
    val lessonStart = intArrayOf(0, 3, 7, 13, 19, 22, 26, 30, 35, 39, 44, 48, 52, 56, 61, 66, 72, 76, 80, 84, 88, 92, 96, 100, 104, 109, 113, 117, 121, 127, 130, 133, 137, 142, 146, 150, 153, 158, 162, 166, 170, 174, 179, 184, 188, 191, 195, 200, 204, 209, 214, 219, 224, 228, 232, 238, 243, 247, 251, 256, 260, 264, 269, 272, 276, 280, 283, 287, 291, 295, 299, 303, 307, 310, 314, 318, 322, 326, 330, 334, 338, 342, 346, 350, 355, 359, 363, 367, 371, 376, 381, 386, 391, 395, 400, 404, 408, 412, 416, 420)
    // answerPage[n] = page in the answer key where lesson n's answers are
    val answerPage = intArrayOf(0, 424, 424, 425, 425, 425, 426, 426, 427, 427, 427, 428, 428, 429, 429, 430, 430, 431, 431, 432, 432, 433, 433, 434, 434, 435, 435, 435, 436, 437, 437, 437, 438, 438, 439, 439, 439, 440, 440, 440, 441, 441, 442, 442, 443, 443, 444, 444, 445, 446, 446, 447, 447, 448, 449, 449, 450, 451, 451, 452, 453, 453, 454, 454, 454, 455, 455, 455, 456, 457, 457, 457, 458, 458, 458, 459, 459, 459, 460, 460, 461, 461, 462, 462, 463, 463, 463, 464, 464, 465, 466, 466, 467, 468, 468, 469, 470, 470, 471, 472)

    fun lessonOf(page: Int): Int {
        if (page < lessonStart[1] || page > LESSONS_END) return 0
        var r = 1
        for (n in 1..99) if (lessonStart[n] <= page) r = n
        return r
    }

    fun lessonEnd(n: Int): Int = if (n >= 99) LESSONS_END else lessonStart[n + 1] - 1

    fun label(page: Int): String = when {
        page < lessonStart[1] -> "Intro"
        page <= LESSONS_END -> "Lesson " + lessonOf(page)
        page < TRANSCRIPTS -> "Answer Key"
        page < PODCASTS -> "Transcripts"
        else -> "Podcasts"
    }
}
