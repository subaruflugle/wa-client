package com.subaruflugle.wchat

data class Country(val name: String, val dial: String, val iso: String)

object Countries {
    val all = listOf(
        Country("مصر", "+20", "EG"),
        Country("السعودية", "+966", "SA"),
        Country("الإمارات", "+971", "AE"),
        Country("الكويت", "+965", "KW"),
        Country("قطر", "+974", "QA"),
        Country("البحرين", "+973", "BH"),
        Country("عمان", "+968", "OM"),
        Country("الأردن", "+962", "JO"),
        Country("لبنان", "+961", "LB"),
        Country("العراق", "+964", "IQ"),
        Country("سوريا", "+963", "SY"),
        Country("فلسطين", "+970", "PS"),
        Country("اليمن", "+967", "YE"),
        Country("السودان", "+249", "SD"),
        Country("ليبيا", "+218", "LY"),
        Country("تونس", "+216", "TN"),
        Country("الجزائر", "+213", "DZ"),
        Country("المغرب", "+212", "MA"),
        Country("موريتانيا", "+222", "MR"),
        Country("الصومال", "+252", "SO"),
        Country("تركيا", "+90", "TR"),
        Country("الولايات المتحدة", "+1", "US"),
        Country("بريطانيا", "+44", "GB"),
        Country("ألمانيا", "+49", "DE"),
        Country("فرنسا", "+33", "FR"),
        Country("إيطاليا", "+39", "IT"),
        Country("إسبانيا", "+34", "ES"),
        Country("هولندا", "+31", "NL"),
        Country("بلجيكا", "+32", "BE"),
        Country("السويد", "+46", "SE"),
        Country("النرويج", "+47", "NO"),
        Country("الدنمارك", "+45", "DK"),
        Country("روسيا", "+7", "RU"),
        Country("الهند", "+91", "IN"),
        Country("باكستان", "+92", "PK"),
        Country("إندونيسيا", "+62", "ID"),
        Country("ماليزيا", "+60", "MY"),
        Country("نيجيريا", "+234", "NG"),
        Country("جنوب أفريقيا", "+27", "ZA"),
        Country("كينيا", "+254", "KE")
    )

    fun byIso(iso: String): Country = all.firstOrNull { it.iso == iso } ?: all.first()
}
