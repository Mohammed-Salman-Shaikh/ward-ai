package fixture

fun load(path: String) {
    try {
        read(path)
    } catch (e: Exception) {
        throw e
    }
}

fun first(path: String) {
    try {
        read(path)
    } catch (e: IllegalStateException) {
        log(e)
    } catch (e: CancellationException) {
        throw e
    }
}

fun narrower(path: String) {
    try {
        read(path)
    } catch (e: Exception) {
        throw e
    } catch (e: CancellationException) {
        log(e)
    }
}

fun unrelated(path: String) {
    try {
        read(path)
    } catch (e: CancellationException) {
        throw e
    } catch (e: OutOfMemoryError) {
        log(e)
    }
}
