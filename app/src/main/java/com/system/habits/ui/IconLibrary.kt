package com.system.habits.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.AddCircle
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.DateRange
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Face
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.ui.graphics.vector.ImageVector

/** Curated, original picker set built from AndroidX core icons and emoji.
 *  Keys are stored in habit.icon as "ic:<key>"; emoji are stored as the emoji itself. */
data class PickerIcon(val key: String, val label: String, val vector: ImageVector)

val ICON_LIBRARY: Map<String, PickerIcon> = listOf(
    PickerIcon("star", "Star", Icons.Outlined.Star),
    PickerIcon("favorite", "Heart", Icons.Outlined.Favorite),
    PickerIcon("home", "Home", Icons.Outlined.Home),
    PickerIcon("person", "Person", Icons.Outlined.Person),
    PickerIcon("checkcircle", "Check circle", Icons.Outlined.CheckCircle),
    PickerIcon("done", "Done", Icons.Outlined.Done),
    PickerIcon("notifications", "Bell", Icons.Outlined.Notifications),
    PickerIcon("date", "Calendar", Icons.Outlined.DateRange),
    PickerIcon("addcircle", "Plus circle", Icons.Outlined.AddCircle),
    PickerIcon("account", "Account", Icons.Outlined.AccountCircle),
    PickerIcon("face", "Face", Icons.Outlined.Face),
    PickerIcon("thumbup", "Thumbs up", Icons.Outlined.ThumbUp),
    PickerIcon("create", "Pencil", Icons.Outlined.Create),
    PickerIcon("build", "Wrench", Icons.Outlined.Build),
    PickerIcon("list", "List", Icons.Outlined.List),
    PickerIcon("search", "Search", Icons.Outlined.Search),
    PickerIcon("lock", "Lock", Icons.Outlined.Lock),
    PickerIcon("email", "Mail", Icons.Outlined.Email),
    PickerIcon("call", "Phone", Icons.Outlined.Call),
    PickerIcon("cart", "Cart", Icons.Outlined.ShoppingCart),
    PickerIcon("settings", "Settings", Icons.Outlined.Settings),
    PickerIcon("info", "Info", Icons.Outlined.Info),
    PickerIcon("warning", "Warning", Icons.Outlined.Warning),
    PickerIcon("place", "Pin", Icons.Outlined.LocationOn),
    PickerIcon("play", "Play", Icons.Outlined.PlayArrow),
    PickerIcon("refresh", "Refresh", Icons.Outlined.Refresh),
    PickerIcon("delete", "Trash", Icons.Outlined.Delete),
    PickerIcon("send", "Send", Icons.Outlined.Send),
    PickerIcon("menu", "Menu", Icons.Outlined.Menu),
    PickerIcon("starfilled", "Gold star", Icons.Filled.Star)
).associateBy { it.key }

data class IconSection(val title: String, val keys: List<String>)

val ICON_SECTIONS: List<IconSection> = listOf(
    IconSection("ESSENTIALS", listOf("star", "favorite", "home", "done", "notifications", "date", "addcircle", "info")),
    IconSection("MIND & BODY", listOf("face", "favorite", "thumbup", "person", "checkcircle", "account")),
    IconSection("WORK & STUDY", listOf("create", "list", "search", "lock", "settings", "email", "call", "build")),
    IconSection("HEALTH & LIFE", listOf("checkcircle", "favorite", "place", "play", "refresh", "cart", "send", "menu")),
    IconSection("MORE", listOf("starfilled", "warning", "delete"))
)

data class EmojiEntry(val emoji: String, val label: String, val keywords: String)
data class EmojiSection(val title: String, val entries: List<EmojiEntry>)

val EMOJI_SECTIONS: List<EmojiSection> = listOf(
    EmojiSection("SPORTS", listOf(
        EmojiEntry("\u26BD", "Soccer ball", "soccer football sport ball"),
        EmojiEntry("\uD83C\uDFC0", "Basketball", "basketball sport ball"),
        EmojiEntry("\uD83C\uDFBE", "Tennis", "tennis sport ball"),
        EmojiEntry("\uD83C\uDFC3", "Running", "run running jog exercise sport"),
        EmojiEntry("\uD83D\uDEB4", "Cycling", "cycle cycling bike sport"),
        EmojiEntry("\uD83C\uDFCA", "Swimming", "swim swimming sport"),
        EmojiEntry("\uD83E\uDD4A", "Boxing", "boxing fight sport"),
        EmojiEntry("\uD83E\uDDD8", "Yoga", "yoga meditate stretch calm"),
        EmojiEntry("\uD83C\uDF99\uFE0F", "Target", "target goal aim sport"),
        EmojiEntry("\uD83C\uDFC6", "Trophy", "trophy win achievement sport")
    )),
    EmojiSection("FOOD AND BEVERAGES", listOf(
        EmojiEntry("\uD83C\uDF4E", "Apple", "apple fruit food healthy"),
        EmojiEntry("\uD83E\uDD57", "Salad", "salad food healthy lunch"),
        EmojiEntry("\uD83C\uDF54", "Burger", "burger food junk"),
        EmojiEntry("\u2615", "Coffee", "coffee drink caffeine"),
        EmojiEntry("\uD83D\uDCA7", "Water drop", "water drink hydrate"),
        EmojiEntry("\uD83E\uDD5B", "Milk", "milk drink dairy"),
        EmojiEntry("\uD83C\uDF4C", "Banana", "banana fruit food"),
        EmojiEntry("\uD83E\uDD55", "Carrot", "carrot vegetable food healthy"),
        EmojiEntry("\uD83C\uDF47", "Grapes", "grapes fruit food"),
        EmojiEntry("\uD83C\uDF5E", "Bread", "bread food breakfast")
    )),
    EmojiSection("NATURE & HEALTH", listOf(
        EmojiEntry("\uD83C\uDF3F", "Leaf", "leaf nature green health"),
        EmojiEntry("\u2600\uFE0F", "Sun", "sun morning wake early"),
        EmojiEntry("\uD83C\uDF19", "Moon", "moon night sleep"),
        EmojiEntry("\uD83D\uDCAA", "Muscle", "muscle strength gym exercise"),
        EmojiEntry("\u2764\uFE0F", "Heart", "heart health love"),
        EmojiEntry("\uD83C\uDF3C", "Flower", "flower nature calm")
    )),
    EmojiSection("STUDY & OBJECTS", listOf(
        EmojiEntry("\uD83D\uDCDA", "Books", "books study reading learn"),
        EmojiEntry("\uD83D\uDCBB", "Laptop computer", "computer work laptop code"),
        EmojiEntry("\u270F\uFE0F", "Pencil", "pencil write study"),
        EmojiEntry("\uD83D\uDCD6", "Book", "book reading study"),
        EmojiEntry("\u23F1\uFE0F", "Stopwatch", "time timer focus minutes"),
        EmojiEntry("\uD83C\uDFA7", "Headphones", "music headphones focus"),
        EmojiEntry("\uD83C\uDFB8", "Guitar", "guitar music practice"),
        EmojiEntry("\uD83D\uDCB0", "Money bag", "money finance save"),
        EmojiEntry("\u2B50", "Star", "star goal achievement")
    ))
)

fun vectorForStoredIcon(icon: String): ImageVector? {
    if (!icon.startsWith("ic:")) return null
    return ICON_LIBRARY[icon.removePrefix("ic:")]?.vector
}
