package com.smsledger.app.domain

/**
 * Turns messy bank merchant strings into a stable key, so the same shop groups together:
 * "MANHA FOODS DHAKA", "MANHA FOODS >DHAKA" and "MANHA FOODS DHA" all become "MANHA FOODS".
 */
object MerchantNormalizer {
    /** City and company suffixes that banks append or truncate. */
    private val trailingNoise = setOf(
        "DHAKA", "DHAK", "DHA", "DH", "BD", "BGD", "BANGLADESH", "CHITTAGONG", "CTG",
        "LTD", "LIMITED", "LIMITE", "LIMIT", "PLC", "CO",
    )

    fun normalize(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var tokens = raw.uppercase()
            .replace(Regex("[>*#|_]"), " ")
            .replace(Regex("[.,]+(\\s|$)"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            // Store and terminal codes: standalone numbers with 3+ digits.
            .filterNot { it.length >= 3 && it.all(Char::isDigit) }
        // Drop city/company noise and single-letter truncation leftovers from the end.
        while (tokens.size > 1 && (tokens.last() in trailingNoise || tokens.last().length == 1)) {
            tokens = tokens.dropLast(1)
        }
        return tokens.joinToString(" ").trim().ifEmpty { null }
    }
}

/**
 * Bundled merchant knowledge for Bangladesh: keyword -> built-in category key ([CategoryKeys]).
 * Matching is on whole words of the normalised merchant. User rules always win over this table.
 */
object MerchantCatalog {
    private val table: List<Pair<String, List<String>>> = listOf(
        // Checked first so e.g. "DPS INSTALLMENT" is savings rather than anything else.
        CategoryKeys.SAVINGS to listOf(
            "DPS", "FDR", "FIXED DEPOSIT", "TERM DEPOSIT", "SANCHAYAPATRA", "SANCHAYPATRA", "SAVINGS CERTIFICATE", "SAVINGS SCHEME",
            "MUTUAL FUND", "INVESTMENT", "BROKERAGE", "SECURITIES", "BO ACCOUNT",
        ),
        CategoryKeys.FOOD to listOf(
            "FOOD", "FOODS", "KFC", "PIZZA", "PIZZA HUT", "DOMINOS", "BURGER", "BURGER KING", "CAFE", "COFFEE", "STARBUCKS",
            "RESTAURANT", "RESTURANT", "RESTORA", "KITCHEN", "BIRYANI", "KACCHI", "KACCHI BHAI", "SULTANS DINE", "BAKERY",
            "SWEETS", "FOODPANDA", "HUNGRYNAKI", "CHILLOX", "TAKEOUT", "MADCHEF", "NORTH END", "GLORIA JEANS", "DINE", "GRILL",
        ),
        CategoryKeys.GROCERIES to listOf(
            "UNIMART", "SHWAPNO", "MEENA BAZAR", "AGORA", "PRINCE BAZAR", "CHALDAL", "DAILY SHOPPING", "BENGAL MEAT",
            "SUPER SHOP", "SUPERSHOP", "LAVENDER", "KHULSHI MART", "NANDAN", "GROCERY", "MART",
        ),
        CategoryKeys.HEALTH to listOf(
            "PHARMACY", "PHARMA", "MEDICINE", "HOSPITAL", "CLINIC", "DIAGNOSTIC", "LAZZ", "LABAID", "IBN SINA", "POPULAR",
            "UNITED HOSPITAL", "EVERCARE", "SQUARE HOSPITAL", "DENTAL", "OPTICS",
        ),
        CategoryKeys.TRANSPORT to listOf(
            "UBER", "PATHAO", "OBHAI", "SHOHOZ", "FUEL", "FILLING STATION", "PETROL", "CNG", "RAILWAY", "METRO RAIL", "PARKING",
        ),
        CategoryKeys.TRAVEL to listOf(
            "RESORT", "HOTEL", "BIMAN", "US-BANGLA", "US BANGLA", "NOVOAIR", "AIRLINES", "AIRWAYS", "AGODA", "BOOKING", "GOZAYAAN",
            "SHAREETRIP", "MOTEL", "INN",
        ),
        CategoryKeys.BILLS to listOf(
            "DESCO", "DPDC", "TITAS", "WASA", "NESCO", "GRAMEENPHONE", "ROBI", "BANGLALINK", "TELETALK", "AIRTEL", "BTCL",
            "CARNIVAL", "LINK3", "AMBERIT", "ELECTRICITY", "PREPAID METER", "INTERNET", "BROADBAND",
        ),
        CategoryKeys.SHOPPING to listOf(
            "DARAZ", "AARONG", "YELLOW", "BATA", "APEX", "LOTTO", "ECSTASY", "RICHMAN", "FASHION", "MALL", "ELECTRONICS",
            "RANGS", "VAPOR", "VAPE", "GADGET", "PICKABOO", "STAR TECH", "RYANS", "SHOP", "STORE", "SHOPR", "ARCADE",
            "BOUTIQUE", "COSMETICS",
        ),
        CategoryKeys.ENTERTAINMENT to listOf("CINEPLEX", "CINEMA", "BLOCKBUSTER", "GAMING", "STEAM", "PLAYSTATION", "BOWLING", "FANTASY KINGDOM"),
        CategoryKeys.SUBSCRIPTIONS to listOf(
            "NETFLIX", "SPOTIFY", "YOUTUBE", "GOOGLE", "APPLE", "ICLOUD", "CHORKI", "HOICHOI", "BONGO", "AMAZON PRIME",
            "CHATGPT", "OPENAI", "ADOBE", "MICROSOFT", "CANVA", "ANTHROPIC", "CLAUDE",
        ),
        CategoryKeys.EDUCATION to listOf("SCHOOL", "COLLEGE", "UNIVERSITY", "ACADEMY", "COACHING", "TUITION", "COURSERA", "UDEMY", "10 MINUTE SCHOOL"),
        CategoryKeys.FEES to listOf("FEE", "FEES", "CHARGE", "CHARGES", "VAT", "TAX", "EXCISE DUTY"),
    )

    /**
     * Payment gateways and QR networks hide the real shop, so they are never auto-categorised
     * (and never sent to online lookup). The user assigns them by hand.
     */
    private val gateways = listOf("BANGLA QR", "QR PAYMENT", "SSLCOMMERZ", "SSL COMMERZ", "AAMARPAY", "SHURJOPAY", "PORTWALLET", "NAGAD PAYMENT")

    private val compiled: List<Pair<String, Regex>> = table.flatMap { (category, keywords) ->
        keywords.map { kw -> category to Regex("(^|\\s)${Regex.escape(kw)}(\\s|$)") }
    }

    fun isGateway(merchantClean: String): Boolean = gateways.any { merchantClean.contains(it) }

    /** Built-in category key for a normalised merchant, or null if unknown or a gateway. */
    fun categoryFor(merchantClean: String?): String? {
        if (merchantClean.isNullOrBlank() || isGateway(merchantClean)) return null
        return compiled.firstOrNull { (_, regex) -> regex.containsMatchIn(merchantClean) }?.first
    }
}
