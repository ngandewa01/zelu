package com.koolicream.zelu

// The thin line icons for categories people make themselves. The icon they picked is kept as "i:<key>" (CatIcons.picker); each key has
// a line icon here, drawn on the same 24 grid as the rest, so a category of your own shows its own icon on every screen.

private const val HEART = "M12 20C5 15 3 12 3 8.8A4.6 4.6 0 0 1 12 7a4.6 4.6 0 0 1 9 1.8C21 12 19 15 12 20z"
private const val PLANE = "M21 3L10 14M21 3l-6.5 18-4.5-7-7-4.5z"
private const val BUS = "M5 4h14v13H5zM5 11h14M8 17v3M16 17v3M8 14h.01M16 14h.01"
private const val BIKE = "M6 20a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM18 20a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM6 16l4-8h5l3 8M10 8l4 8M8 6h3M15 8l-1-3h3"
private const val PUMP = "M5 21V4h9v17M3 21h13M5 10h9M14 8l5 4v6a1.5 1.5 0 0 1-3 0v-4h-2"
private const val CUP = "M4 8h13v6a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5zM17 9h1.5a2.5 2.5 0 0 1 0 5H17M8 3v2M12 3v2"
private const val GLASS = "M5 4h14l-7 8zM12 12v8M8 20h8"
private const val PIZZA = "M4 6c5-3 11-3 16 0l-8 15zM5.5 9c4-2 9-2 13 0M11 12h.01M13 15h.01"
private const val CAKE = "M4 20v-7h16v7zM4 16c2.7 2 5.3-2 8 0s5.3-2 8 0M12 13V9M12 5v.01M3 20h18"
private const val ICE = "M7 10a5 5 0 0 1 10 0zM8 10l4 11 4-11"
private const val CART = "M3 4h2l3 11h10l2-8H6M9 20h.01M17 20h.01"
private const val SHIRT = "M8 4L3 7l2 4 2-1v10h10V10l2 1 2-4-5-3a4 4 0 0 1-8 0z"
private const val GEM = "M7 4h10l4 5-9 11L3 9zM3 9h18M9 9l3 11 3-11"
private const val WATCH = "M12 17a5 5 0 1 0 0-10 5 5 0 0 0 0 10zM12 10v2l1.5 1M9 7l.5-4h5l.5 4M9 17l.5 4h5l.5-4"
private const val SCISSORS = "M6 9a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM6 21a3 3 0 1 0 0-6 3 3 0 0 0 0 6zM8.5 8L20 18M8.5 16L20 6"
private const val CAMERA = "M3 8h4l2-3h6l2 3h4v12H3zM12 17a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7z"
private const val WRENCH = "M14 7a4.5 4.5 0 0 1 6-3l-3 3 .5 2.5L20 10l1-1a4.5 4.5 0 0 1-6.5 4L7 20.5 3.5 17 11 9.5A4.5 4.5 0 0 1 14 7z"
private const val BULB = "M9 17a6 6 0 1 1 6 0v1H9zM10 21h4"
private const val SOFA = "M5 12V8a3 3 0 0 1 3-3h8a3 3 0 0 1 3 3v4M3 12h4v3h10v-3h4v6H3zM6 18v2M18 18v2"
private const val BED = "M3 19V6M3 15h18v4M21 15v-2a3 3 0 0 0-3-3h-7v5M7 12h.01"
private const val BRUSH = "M20 4L10 14M10 14a3 3 0 0 0-5 2c0 2-1 3-2 4 4 0 8 0 8-3.5A3 3 0 0 0 10 14z"
private const val LEAF = "M5 19C4 10 9 5 20 4c0 11-6 16-13 14M5 20c2-5 5-8 10-11"
private const val UMBRELLA = "M3 12a9 9 0 0 1 18 0zM12 12v6a2 2 0 0 1-4 0M12 3v0"
private const val LAPTOP = "M5 5h14v10H5zM2 19h20"
private const val HEADPHONES = "M4 15v-3a8 8 0 0 1 16 0v3M4 14h3v6H4zM17 14h3v6h-3z"
private const val PRINTER = "M7 9V4h10v5M5 17H3V9h18v8h-2M7 14h10v6H7z"
private const val CHIP = "M7 7h10v10H7zM10 3v4M14 3v4M10 17v4M14 17v4M3 10h4M3 14h4M17 10h4M17 14h4"
private const val PAD = "M7 8h10a4 4 0 0 1 4 4v2a3 3 0 0 1-5.5 1.5h-7A3 3 0 0 1 3 14v-2a4 4 0 0 1 4-4zM8 10.5v3M6.5 12h3M16 12h.01"
private const val BALL = "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM12 3v18M3 12h18M6 5.5c3 4 3 9 0 13M18 5.5c-3 4-3 9 0 13"
private const val MIC = "M12 14a3 3 0 0 0 3-3V6a3 3 0 0 0-6 0v5a3 3 0 0 0 3 3zM6 11a6 6 0 0 0 12 0M12 17v4"
private const val BOOK = "M12 6c-2-2-5-2-9-2v14c4 0 7 0 9 2 2-2 5-2 9-2V4c-4 0-7 0-9 2zM12 6v14"
private const val PAW = "M12 12c-3 0-5 3-5 5.5S9 20 12 20s5 0 5-2.5S15 12 12 12zM5 11h.01M9 6.5h.01M15 6.5h.01M19 11h.01"
private const val SMILE = "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM8.5 14a4 4 0 0 0 7 0M9 9.5h.01M15 9.5h.01"
private const val GIFT = "M4 11h16v9H4zM3 7h18v4H3zM12 7v13M12 7C8 7 7 3 9.5 3 11 3 12 5 12 7c0-2 1-4 2.5-4C17 3 16 7 12 7z"
private const val STAR = "M12 3l2.7 5.7 6.3.8-4.6 4.3 1.2 6.2-5.6-3.1L6.4 20l1.2-6.2L3 9.5l6.3-.8z"
private const val WORK = "M3 8h18v12H3zM9 8V5h6v3M3 13h18"
private const val REPEAT = "M4 11a7 7 0 0 1 12-4l3 3M19 5v5h-5M20 13a7 7 0 0 1-12 4l-3-3M5 19v-5h5"
private const val COIN = "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM9 8h6M9 11h6M9 8c5 0 5 6 0 6l4 3"
private const val GLOBE = "M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18zM3 12h18M12 3c3.5 5 3.5 13 0 18M12 3c-3.5 5-3.5 13 0 18"
private const val CASE = "M5 8h14v12H5zM9 8V4h6v4M9 12v4M15 12v4"
private const val SPOT = "M12 21s7-6 7-11a7 7 0 0 0-14 0c0 5 7 11 7 11zM12 12.5a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5z"
private const val TRUCK = "M2 6h12v11H2zM14 10h4l4 4v3h-8zM6 20h.01M18 20h.01"
private const val PARKING = "M4 4h16v16H4zM9.5 17V8h3.5a2.5 2.5 0 0 1 0 5.5H9.5"
private const val TEMPLE = "M12 2v3M12 5c-1 4-4 5-6 8h12c-2-3-5-4-6-8zM6 13v8h12v-8M10 21v-4h4v4"
private const val BOAT = "M3 15h18l-3 5H6zM12 15V3l6 9h-6M12 6l-5 6h5"
private const val WAVES = "M2 9c2.5-2 5 2 7.5 0s5 2 7.5 0 3-.5 5 0M2 15c2.5-2 5 2 7.5 0s5 2 7.5 0 3-.5 5 0"
private const val HAMMER = "M14 4l6 6-3 3-6-6zM12.5 8.5L4 17l3 3 8.5-8.5"
private const val DICE = "M4 4h16v16H4zM8.5 8.5h.01M15.5 8.5h.01M12 12h.01M8.5 15.5h.01M15.5 15.5h.01"
private const val CALC = "M6 3h12v18H6zM9 7h6M9 12h.01M12 12h.01M15 12h.01M9 16h.01M12 16h.01M15 16h.01"
private const val PULSE = "M3 12h4l2-6 4 12 2-6h6"

/** The line icon for a key of the category picker. */
internal fun ownIcon(key: String): String = when (key) {
    "restaurant" -> LineIcons.CAT_FOOD; "coffee", "cookie" -> CUP; "pizza", "fastfood" -> PIZZA; "bakery", "cake" -> CAKE; "icecream" -> ICE; "drinks", "liquor" -> GLASS
    "grocery", "cart" -> CART; "basket" -> LineIcons.CAT_GROCERIES
    "car", "taxi", "motorsport" -> LineIcons.CAT_TRANSPORT; "bus", "train" -> BUS; "fuel", "ev" -> PUMP; "bike", "cycle", "scooter" -> BIKE; "parking" -> PARKING; "toll", "money", "dollar", "loyalty" -> COIN
    "walk", "hiking", "elderly", "psych" -> LineIcons.PERSON; "sailing", "boat" -> BOAT; "truck" -> TRUCK
    "flight" -> PLANE; "beach", "umbrella" -> UMBRELLA; "hotel", "bed" -> BED; "luggage" -> CASE; "map", "explore" -> SPOT; "public", "language" -> GLOBE
    "bag" -> LineIcons.CAT_SHOPPING; "clothes" -> SHIRT; "watch" -> WATCH; "jewel" -> GEM; "face", "child" -> SMILE; "cut" -> SCISSORS; "camera" -> CAMERA; "storefront" -> LineIcons.STORE; "sell" -> LineIcons.TAG; "redeem", "gift" -> GIFT
    "home" -> LineIcons.HOUSE; "chair", "weekend" -> SOFA; "kitchen", "laundry" -> LineIcons.WATER; "bulb" -> BULB; "gas", "fireplace", "fire" -> LineIcons.FLAME; "build", "gavel" -> HAMMER; "plumbing", "tools" -> WRENCH
    "electric", "bolt", "meter" -> LineIcons.CAT_BILLS; "paint", "clean" -> BRUSH; "garden", "flower", "spa" -> LEAF; "lock" -> LineIcons.LOCK; "shower", "bathtub", "water" -> LineIcons.DROP; "pool" -> WAVES
    "laptop", "keyboard" -> LAPTOP; "phone" -> LineIcons.PHONE; "headphones" -> HEADPHONES; "tv", "monitor", "movie", "theatre" -> LineIcons.TV; "print" -> PRINTER; "wifi", "router", "podcast" -> LineIcons.WIFI; "mouse", "usb", "memory" -> CHIP; "speaker", "music" -> LineIcons.MUSIC
    "receipt" -> LineIcons.RECEIPT; "description" -> LineIcons.FILE; "heart", "charity", "handshake" -> HEART; "heartmon", "selfcare" -> PULSE; "fitness" -> LineIcons.GYM; "medicine", "vaccine", "healing" -> LineIcons.PILL
    "pharmacy", "hospital", "biotech" -> LineIcons.CAT_HEALTH; "visibility" -> LineIcons.LID + LineIcons.PUPIL; "game" -> PAD; "cricket", "football", "basketball", "tennis" -> BALL; "casino", "attract" -> DICE; "mic" -> MIC
    "school" -> LineIcons.SCHOOL; "book" -> BOOK; "calc" -> CALC; "draw" -> LineIcons.PENCIL; "pets" -> PAW; "party", "star" -> STAR; "cash" -> LineIcons.CASH; "wallet", "credit" -> LineIcons.CARD; "bank" -> LineIcons.BANK
    "savings", "trend" -> LineIcons.TREND; "repeat" -> REPEAT; "work" -> WORK; "temple", "mosque", "church" -> TEMPLE
    else -> LineIcons.TAG
}
