object I18n {
    var lang by mutableStateOf("yi"); private set
    var chosen by mutableStateOf(false); private set
    var guideShown by mutableStateOf(true); private set

    /** 0 凉山拼音 1 国际拼音(IPA)，赋值即持久化 */
    var pyMode: Int = 0
        private set(value) {
            field = value
            if (::sp.isInitialized) sp.edit().putInt("pym", value).apply()
        }

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("yi_lang", Context.MODE_PRIVATE)
        lang = sp.getString("lang", "yi") ?: "yi"
        chosen = sp.getBoolean("chosen", false)
        guideShown = sp.getBoolean("guide", false)
        pyMode = sp.getInt("pym", 0)   // 这里用 backing field 也行，init 里 sp 刚就绪，走 setter 同样安全
        ...
    }

    // ❌ 删掉这一行：fun setPyMode(m: Int) { pyMode = m; sp.edit()... }
}
