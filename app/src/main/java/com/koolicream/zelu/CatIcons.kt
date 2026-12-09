package com.koolicream.zelu

import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.rounded.HomeWork
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material.icons.rounded.LocalFlorist
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.LocalBar
import androidx.compose.material.icons.rounded.Liquor
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.TwoWheeler
import androidx.compose.material.icons.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.LocalTaxi
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.EvStation
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Vaccines
import androidx.compose.material.icons.rounded.Elderly
import androidx.compose.material.icons.rounded.LocalPizza
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.BakeryDining
import androidx.compose.material.icons.rounded.Icecream
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Chair
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PropaneTank
import androidx.compose.material.icons.rounded.Construction
import androidx.compose.material.icons.rounded.Plumbing
import androidx.compose.material.icons.rounded.ElectricalServices
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.SportsCricket
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material.icons.rounded.TempleHindu
import androidx.compose.material.icons.rounded.Mosque
import androidx.compose.material.icons.rounded.Church
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.RequestQuote
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.MoneyOff
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.RealEstateAgent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector

// Line icons for categories (replaces the old emoji). Custom categories store "i:<key>".
object CatIcons {
    // key -> icon, in the order shown in the "new category" picker.
    val picker: LinkedHashMap<String, ImageVector> = linkedMapOf(
        "restaurant" to Icons.Rounded.Restaurant, "basket" to Icons.Rounded.ShoppingBasket,
        "cart" to Icons.Rounded.ShoppingCart, "fuel" to Icons.Rounded.LocalGasStation,
        "car" to Icons.Rounded.DirectionsCar, "bus" to Icons.Rounded.DirectionsBus,
        "flight" to Icons.Rounded.Flight, "beach" to Icons.Rounded.BeachAccess,
        "home" to Icons.Rounded.Home, "receipt" to Icons.Rounded.Receipt,
        "bolt" to Icons.Rounded.Bolt, "water" to Icons.Rounded.WaterDrop,
        "wifi" to Icons.Rounded.Wifi, "phone" to Icons.Rounded.PhoneAndroid,
        "movie" to Icons.Rounded.Movie, "music" to Icons.Rounded.MusicNote,
        "game" to Icons.Rounded.SportsEsports, "coffee" to Icons.Rounded.LocalCafe,
        "heart" to Icons.Rounded.Favorite, "fitness" to Icons.Rounded.FitnessCenter,
        "school" to Icons.Rounded.School, "book" to Icons.AutoMirrored.Rounded.MenuBook,
        "child" to Icons.Rounded.ChildCare, "pets" to Icons.Rounded.Pets,
        "cut" to Icons.Rounded.ContentCut, "laundry" to Icons.Rounded.LocalLaundryService,
        "clean" to Icons.Rounded.CleaningServices, "tools" to Icons.Rounded.Handyman,
        "gift" to Icons.Rounded.CardGiftcard, "work" to Icons.Rounded.Work,
        "cash" to Icons.Rounded.Payments, "wallet" to Icons.Rounded.AccountBalanceWallet,
        "bank" to Icons.Rounded.AccountBalance, "trend" to Icons.AutoMirrored.Rounded.TrendingUp,
        "repeat" to Icons.Rounded.Autorenew, "star" to Icons.Rounded.Star,
        // Life's bigger moments and everyday things a category may be for.
        "party" to Icons.Rounded.Celebration,
        "cake" to Icons.Rounded.Cake,
        "jewel" to Icons.Rounded.Diamond,
        "clothes" to Icons.Rounded.Checkroom,
        "bag" to Icons.Rounded.ShoppingBag,
        "watch" to Icons.Rounded.Watch,
        "flower" to Icons.Rounded.LocalFlorist,
        "camera" to Icons.Rounded.CameraAlt,
        "drinks" to Icons.Rounded.LocalBar,
        "liquor" to Icons.Rounded.Liquor,
        "spa" to Icons.Rounded.Spa,
        "face" to Icons.Rounded.Face,
        "hotel" to Icons.Rounded.Hotel,
        "luggage" to Icons.Rounded.Luggage,
        "train" to Icons.Rounded.Train,
        "bike" to Icons.Rounded.TwoWheeler,
        "cycle" to Icons.Rounded.DirectionsBike,
        "taxi" to Icons.Rounded.LocalTaxi,
        "parking" to Icons.Rounded.LocalParking,
        "toll" to Icons.Rounded.Toll,
        "ev" to Icons.Rounded.EvStation,
        "medicine" to Icons.Rounded.Medication,
        "pharmacy" to Icons.Rounded.LocalPharmacy,
        "hospital" to Icons.Rounded.LocalHospital,
        "vaccine" to Icons.Rounded.Vaccines,
        "elderly" to Icons.Rounded.Elderly,
        "pizza" to Icons.Rounded.LocalPizza,
        "fastfood" to Icons.Rounded.Fastfood,
        "bakery" to Icons.Rounded.BakeryDining,
        "icecream" to Icons.Rounded.Icecream,
        "grocery" to Icons.Rounded.LocalGroceryStore,
        "tv" to Icons.Rounded.Tv,
        "laptop" to Icons.Rounded.Laptop,
        "headphones" to Icons.Rounded.Headphones,
        "print" to Icons.Rounded.Print,
        "chair" to Icons.Rounded.Chair,
        "kitchen" to Icons.Rounded.Kitchen,
        "bulb" to Icons.Rounded.Lightbulb,
        "gas" to Icons.Rounded.PropaneTank,
        "build" to Icons.Rounded.Construction,
        "plumbing" to Icons.Rounded.Plumbing,
        "electric" to Icons.Rounded.ElectricalServices,
        "paint" to Icons.Rounded.Brush,
        "garden" to Icons.Rounded.Park,
        "cricket" to Icons.Rounded.SportsCricket,
        "football" to Icons.Rounded.SportsSoccer,
        "theatre" to Icons.Rounded.Theaters,
        "temple" to Icons.Rounded.TempleHindu,
        "mosque" to Icons.Rounded.Mosque,
        "church" to Icons.Rounded.Church,
        "charity" to Icons.Rounded.VolunteerActivism,
        "savings" to Icons.Rounded.Savings,
        // More icons, so every kind of spend has one.
        "lunch" to Icons.Rounded.LunchDining, "dinner" to Icons.Rounded.DinnerDining,
        "breakfast" to Icons.Rounded.BreakfastDining, "cookie" to Icons.Rounded.Cookie,
        "setmeal" to Icons.Rounded.SetMeal, "sell" to Icons.Rounded.Sell,
        "localmall" to Icons.Rounded.LocalMall, "redeem" to Icons.Rounded.Redeem,
        "storefront" to Icons.Rounded.Storefront, "shop" to Icons.Rounded.Shop,
        "commute" to Icons.Rounded.Commute, "walk" to Icons.Rounded.DirectionsWalk,
        "subway" to Icons.Rounded.Subway, "tram" to Icons.Rounded.Tram,
        "truck" to Icons.Rounded.LocalShipping, "sailing" to Icons.Rounded.Sailing,
        "scooter" to Icons.Rounded.ElectricScooter, "map" to Icons.Rounded.Map,
        "explore" to Icons.Rounded.Explore, "public" to Icons.Rounded.Public,
        "bed" to Icons.Rounded.Bed, "weekend" to Icons.Rounded.Weekend,
        "lock" to Icons.Rounded.Lock, "shower" to Icons.Rounded.Shower,
        "bathtub" to Icons.Rounded.Bathtub, "yard" to Icons.Rounded.Yard,
        "umbrella" to Icons.Rounded.Umbrella, "wash" to Icons.Rounded.Wash,
        "dryclean" to Icons.Rounded.DryCleaning, "pool" to Icons.Rounded.Pool,
        "psych" to Icons.Rounded.Psychology, "selfcare" to Icons.Rounded.SelfImprovement,
        "heal" to Icons.Rounded.Healing, "heartmon" to Icons.Rounded.MonitorHeart,
        "biotech" to Icons.Rounded.Biotech, "casino" to Icons.Rounded.Casino,
        "basketball" to Icons.Rounded.SportsBasketball, "tennis" to Icons.Rounded.SportsTennis,
        "attract" to Icons.Rounded.Attractions, "festival" to Icons.Rounded.Festival,
        "podcast" to Icons.Rounded.Podcasts, "library" to Icons.Rounded.LibraryMusic,
        "science" to Icons.Rounded.Science, "calc" to Icons.Rounded.Calculate,
        "language" to Icons.Rounded.Language, "draw" to Icons.Rounded.Draw,
        "childfriendly" to Icons.Rounded.ChildFriendly, "family" to Icons.Rounded.FamilyRestroom,
        "meter" to Icons.Rounded.ElectricMeter, "security" to Icons.Rounded.Security,
        "description" to Icons.Rounded.Description, "shield" to Icons.Rounded.Shield,
        "loyalty" to Icons.Rounded.Loyalty, "dollar" to Icons.Rounded.AttachMoney,
        "money" to Icons.Rounded.Money, "credit" to Icons.Rounded.CreditScore,
        "handshake" to Icons.Rounded.Handshake, "keyboard" to Icons.Rounded.Keyboard,
        "mouse" to Icons.Rounded.Mouse, "router" to Icons.Rounded.Router,
        "monitor" to Icons.Rounded.Monitor, "speaker" to Icons.Rounded.Speaker,
    )

    // Picker sections, in display order. Keys not listed here fall into "Other".
    private val groups: List<Pair<String, List<String>>> = listOf(
        "Food" to listOf("restaurant", "coffee", "pizza", "fastfood", "bakery", "icecream", "drinks", "liquor", "grocery", "basket",
            "breakfast", "lunch", "dinner", "cookie", "setmeal"),
        "Transport" to listOf("car", "bus", "fuel", "train", "bike", "cycle", "taxi", "parking", "toll", "ev",
            "commute", "subway", "tram", "scooter", "walk", "sailing", "truck"),
        "Travel" to listOf("flight", "beach", "hotel", "luggage", "map", "explore", "public"),
        "Shopping" to listOf("cart", "bag", "clothes", "watch", "jewel", "face", "cut", "camera",
            "shop", "storefront", "localmall", "sell", "redeem", "dryclean"),
        "Home" to listOf("home", "chair", "kitchen", "bulb", "gas", "build", "plumbing", "electric", "paint", "garden", "clean", "laundry", "tools",
            "bed", "weekend", "lock", "shower", "bathtub", "yard", "umbrella", "wash", "pool"),
        "Tech" to listOf("laptop", "phone", "headphones", "tv", "print", "wifi", "keyboard", "mouse", "router", "monitor", "speaker"),
        "Bills" to listOf("receipt", "bolt", "water", "meter", "description", "security", "shield"),
        "Health" to listOf("heart", "fitness", "medicine", "pharmacy", "hospital", "vaccine", "elderly", "spa",
            "psych", "selfcare", "heal", "heartmon", "biotech"),
        "Entertainment" to listOf("movie", "music", "game", "theatre", "cricket", "football",
            "casino", "basketball", "tennis", "attract", "festival", "podcast", "library"),
        "Education" to listOf("school", "book", "science", "calc", "language", "draw"),
        "Family" to listOf("child", "pets", "childfriendly", "family", "handshake"),
        "Gifts" to listOf("gift", "party", "cake", "flower"),
        "Money" to listOf("cash", "wallet", "bank", "savings", "trend", "repeat", "star", "work", "charity",
            "dollar", "money", "credit", "loyalty"),
        "Other" to listOf("temple", "mosque", "church"),
    )

    // The picker as (section, keys) pairs, ready to draw.
    fun sections(): List<Pair<String, List<String>>> {
        val listed = groups.flatMap { it.second }.toSet()
        val rest = picker.keys.filter { it !in listed }
        return groups.map { (name, keys) ->
            name to (keys.filter { it in picker } + if (name == "Other") rest else emptyList())
        }.filter { it.second.isNotEmpty() }
    }

    private val byCategory: Map<String, ImageVector> = mapOf(
        "Unknown" to Icons.Rounded.PriorityHigh,
        "Food" to Icons.Rounded.Restaurant, "Groceries" to Icons.Rounded.ShoppingBasket,
        "Shopping" to Icons.Rounded.ShoppingCart, "Fuel" to Icons.Rounded.LocalGasStation,
        "Travel" to Icons.Rounded.Flight,
        "Bills" to Icons.Rounded.Receipt, "Insurance" to Icons.Rounded.HealthAndSafety, "Entertainment" to Icons.Rounded.Movie,
        "Health" to Icons.Rounded.Favorite, "Fitness" to Icons.Rounded.FitnessCenter, "Education" to Icons.Rounded.School,
        "Rent" to Icons.Rounded.Home, "EMI" to Icons.Rounded.RealEstateAgent,
        "Investment" to Icons.AutoMirrored.Rounded.ShowChart, "Subscriptions" to Icons.Rounded.Autorenew,
        "Personal care" to Icons.Rounded.ContentCut, "ATM / Cash" to Icons.Rounded.LocalAtm,
        "Wallet" to Icons.Rounded.AccountBalanceWallet, "Home services" to Icons.Rounded.Handyman,
        "Donation" to Icons.Rounded.VolunteerActivism, "Transfer" to Icons.Rounded.SwapHoriz,
        "Card bill" to Icons.Rounded.CreditCard, "Bank charges" to Icons.Rounded.MoneyOff, "Income" to Icons.Rounded.Savings,
        "Refund" to Icons.AutoMirrored.Rounded.Undo, "Milk & Dairy" to Icons.Rounded.LocalDrink,
        "Internet" to Icons.Rounded.Wifi, "Mobile" to Icons.Rounded.PhoneAndroid,
        "Laundry" to Icons.Rounded.LocalLaundryService, "Maid" to Icons.Rounded.CleaningServices,
        "Domestic help" to Icons.Rounded.CleaningServices, "Gym" to Icons.Rounded.FitnessCenter,
        "FASTag" to Icons.Rounded.Toll,
        "Salary" to Icons.Rounded.Payments, "Interest" to Icons.Rounded.Paid, "Dividend" to Icons.AutoMirrored.Rounded.TrendingUp,
        "Reimbursement" to Icons.Rounded.RequestQuote, "Rewards" to Icons.Rounded.Star, "Business" to Icons.Rounded.BusinessCenter,
        "Gift" to Icons.Rounded.CardGiftcard, "Rent received" to Icons.Rounded.HomeWork, "Tax refund" to Icons.Rounded.Percent,
    )

    // Icon for a category (standard or custom), or null to fall back to a letter.
    fun forCategory(name: String): ImageVector? {
        byCategory[name]?.let { return it }
        if (name in IncomeCats.custom) return Icons.Rounded.Payments
        val custom = CustomCats.map[name]?.first ?: return null
        return if (custom.startsWith("i:")) picker[custom.removePrefix("i:")] ?: Icons.Rounded.Category else null
    }

    fun forKey(key: String): ImageVector = picker[key] ?: Icons.Rounded.Category
}
