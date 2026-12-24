package com.subaruflugle.wchat

/**
 * Calls into the gomobile-generated classes by reflection on purpose.
 *
 * The AAR is produced at build time, and gomobile's Java naming has changed
 * between versions (class name capitalisation, method casing). Going through
 * one small adapter means a naming change can never break the Kotlin build, and
 * a mismatch shows up as a readable error in Settings instead of a crash.
 */
internal object Bridge {

    private const val PKG = "com.subaruflugle.wchat.wa"
    // gomobile puts the generated classes in a sub-package named after the Go
    // package, so the real names are ...wa.wabridge.Wabridge / ...wa.wabridge.Client.
    // The other spellings are kept as fallbacks.
    private val classNames = listOf(
        "$PKG.wabridge.Wabridge",
        "$PKG.wabridge.WABridge",
        "$PKG.Wabridge"
    )

    private var packageClass: Class<*>? = null
    private var client: Any? = null

    val ready: Boolean
        get() = client != null

    fun newClient(dir: String): Any? {
        val cls = classNames.firstNotNullOfOrNull { name ->
            try {
                Class.forName(name)
            } catch (t: Throwable) {
                null
            }
        } ?: return null
        packageClass = cls
        val method = findStatic(cls, listOf("NewClient", "newClient"), 1) ?: return null
        client = try {
            method.invoke(null, dir)
        } catch (t: Throwable) {
            null
        }
        return client
    }

    fun call(vararg names: String): Any? = callWith(names.toList(), emptyArray())

    fun callWith(names: List<String>, args: Array<out Any?>): Any? {
        val target = client ?: return null
        val method = find(target.javaClass, names, args.size) ?: return null
        return invokeCompat(method, target, args)
    }

    fun call(names: List<String>, vararg args: Any?): Any? {
        val target = client ?: return null
        val method = find(target.javaClass, names, args.size) ?: return null
        return invokeCompat(method, target, args)
    }

    /**
     * gomobile maps Go int to Java long, so a Kotlin Int argument has to be
     * widened before invoke, otherwise every call carrying a number fails.
     */
    private fun invokeCompat(method: java.lang.reflect.Method, target: Any?, args: Array<out Any?>): Any? {
        try {
            return method.invoke(target, *args)
        } catch (first: IllegalArgumentException) {
            val types = method.parameterTypes
            val converted = Array<Any?>(args.size) { i ->
                val a = args[i]
                val t = types[i]
                when {
                    a is Int && (t == java.lang.Long.TYPE || t == java.lang.Long::class.java) -> a.toLong()
                    a is Int && (t == java.lang.Double.TYPE || t == java.lang.Double::class.java) -> a.toDouble()
                    a is Int && (t == java.lang.Float.TYPE || t == java.lang.Float::class.java) -> a.toFloat()
                    else -> a
                }
            }
            return try {
                method.invoke(target, *converted)
            } catch (t: Throwable) {
                null
            }
        } catch (t: Throwable) {
            return null
        }
    }

    private fun find(cls: Class<*>, names: List<String>, argc: Int): java.lang.reflect.Method? {
        for (name in names) {
            val m = cls.methods.firstOrNull { it.name == name && it.parameterCount == argc }
            if (m != null) return m
        }
        // last resort: case-insensitive match
        val wanted = names.map { it.lowercase() }
        return cls.methods.firstOrNull {
            it.parameterCount == argc && wanted.contains(it.name.lowercase())
        }
    }

    private fun findStatic(cls: Class<*>, names: List<String>, argc: Int): java.lang.reflect.Method? =
        find(cls, names, argc)

    fun names(vararg options: String): List<String> = options.toList()
}
