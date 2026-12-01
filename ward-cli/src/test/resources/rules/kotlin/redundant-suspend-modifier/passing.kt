import kotlinx.coroutines.delay

suspend fun pause(): Int {
    delay(1)
    return 1
}

open class Hooked {
    open suspend fun hook() {}
}

class Impl : Hooked() {
    override suspend fun hook() {}
}

actual suspend fun platform() {}

suspend fun inner() {
    delay(1)
}

suspend fun outer() {
    inner()
}
