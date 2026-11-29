package demo

import java.io.File
import java.io.IOException
import java.nio.file.Path as P
import java.util.*
import kotlin.properties.ReadOnlyProperty
import demo.ext.component1
import demo.ext.getValue
import demo.ext.plus
import demo.ext.describe
import java.util.concurrent.TimeUnit

/** Opens a file; see [IOException] and [TimeUnit]. */
fun open(p: P): ReadOnlyProperty<Any?, String>? = null

fun use(f: File?, x: String?) = x?.describe()
