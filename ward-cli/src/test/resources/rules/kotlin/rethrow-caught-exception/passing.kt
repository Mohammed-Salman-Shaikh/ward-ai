package fixture

fun load(path: String) {
    try {
        read(path)
    } catch (e: Exception) {
        throw IllegalStateException("failed", e)
    }
}

fun letThrough(path: String) {
    try {
        read(path)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log(e)
    }
}

fun letThroughToThrowable(path: String) {
    try {
        read(path)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        log(e)
    }
}

fun letThroughNearest(path: String) {
    try {
        read(path)
    } catch (e: java.io.FileNotFoundException) {
        throw e
    } catch (e: java.io.IOException) {
        log(e)
    }
}

fun letThroughSeveral(path: String) {
    try {
        read(path)
    } catch (e: IllegalArgumentException) {
        throw e
    } catch (e: IllegalStateException) {
        log(e)
    } catch (e: RuntimeException) {
        log(e)
    }
}

fun letThroughCustom(path: String) {
    try {
        read(path)
    } catch (e: AppFailure) {
        throw e
    } catch (e: Exception) {
        log(e)
    }
}
