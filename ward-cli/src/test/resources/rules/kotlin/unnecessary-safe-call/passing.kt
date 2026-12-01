class App {
    fun f(q: String?) {
        if (q != null) {
            val b = q?.length
        }
    }
}

class Nullable {
    fun g(s: String?) = s?.length
    fun <T> h(t: T) = t?.hashCode()
}
