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
    private val classNames = listOf("$PKG.Wabridge", "$PKG.WABridge", "$PKG.WaBridge")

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
        return try {
            method.invoke(target, *args)
        } catch (t: Throwable) {
            null
        }
    }

    fun call(names: List<String>, vararg args: Any?): Any? {
        val target = client ?: return null
        val method = find(target.javaClass, names, args.size) ?: return null
        return try {
            method.invoke(target, *args)
        } catch (t: Throwable) {
            null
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
