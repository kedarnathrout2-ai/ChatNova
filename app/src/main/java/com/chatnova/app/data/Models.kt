package com.chatnova.app.data

/** Public profile. Anyone signed in can read this. Never holds the phone number. */
data class UserProfile(
    val uid: String,
    val fullName: String,
    val username: String,
    val bio: String,
    val photoUrl: String?,
)

/** The signed-in user's own account. Only the owner gets the phone number. */
data class MyAccount(
    val profile: UserProfile,
    val phone: String?,
)

data class Country(
    val name: String,
    val iso: String,
    val dialCode: String,
)

object Countries {
    val all: List<Country> = listOf(
        Country("India", "IN", "91"),
        Country("United States", "US", "1"),
        Country("Canada", "CA", "1"),
        Country("United Kingdom", "GB", "44"),
        Country("United Arab Emirates", "AE", "971"),
        Country("Saudi Arabia", "SA", "966"),
        Country("Pakistan", "PK", "92"),
        Country("Bangladesh", "BD", "880"),
        Country("Nepal", "NP", "977"),
        Country("Sri Lanka", "LK", "94"),
        Country("Australia", "AU", "61"),
        Country("Singapore", "SG", "65"),
        Country("Malaysia", "MY", "60"),
        Country("Indonesia", "ID", "62"),
        Country("Philippines", "PH", "63"),
        Country("Japan", "JP", "81"),
        Country("South Korea", "KR", "82"),
        Country("China", "CN", "86"),
        Country("Germany", "DE", "49"),
        Country("France", "FR", "33"),
        Country("Italy", "IT", "39"),
        Country("Spain", "ES", "34"),
        Country("Netherlands", "NL", "31"),
        Country("Brazil", "BR", "55"),
        Country("Mexico", "MX", "52"),
        Country("South Africa", "ZA", "27"),
        Country("Nigeria", "NG", "234"),
        Country("Kenya", "KE", "254"),
    )

    val default: Country = all.first { it.iso == "IN" }
}
