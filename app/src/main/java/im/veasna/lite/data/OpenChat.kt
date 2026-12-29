package im.veasna.lite.data

/**
 * The chat on screen, so its messages don't also make a notification. The same chat can be there twice
 * for a moment, when a notification opens it over itself: the old screen going away counts only while
 * no newer one has taken its place. Changed on the main thread.
 */
class OpenChat {
    @Volatile var chat: String? = null
        private set
    private var screen: Any? = null

    fun opened(chat: String, screen: Any) {
        this.chat = chat
        this.screen = screen
    }

    fun closed(screen: Any) {
        if (this.screen !== screen) return
        chat = null
        this.screen = null
    }
}
