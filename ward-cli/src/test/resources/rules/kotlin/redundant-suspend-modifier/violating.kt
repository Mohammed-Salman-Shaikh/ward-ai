suspend fun answer(): Int {
    return 42
}

suspend fun log(): Int {
    println("x")
    return 1
}

fun plain() {}

suspend fun viaPlain() {
    plain()
}
