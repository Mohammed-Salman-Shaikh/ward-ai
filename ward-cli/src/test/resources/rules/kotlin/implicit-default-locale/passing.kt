package fixture

fun shout(name: String): String = name.uppercase()
fun title(value: String): String = String.format(Locale.ROOT, "%s!", value)

class Holder(val name: String) {
    fun chained() = this.name.uppercase()
    fun call(list: List<String>) = list.first().lowercase()
}
