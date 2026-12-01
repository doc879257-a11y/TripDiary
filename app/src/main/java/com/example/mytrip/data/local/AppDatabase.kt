package com.example.mytrip.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.mytrip.R
import com.example.mytrip.model.Converters
import com.example.mytrip.model.Expense
import com.example.mytrip.model.PackingItem
import com.example.mytrip.model.PlaceEntity
import com.example.mytrip.model.TripEntity
import com.example.mytrip.model.TripNote
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(entities = [PlaceEntity::class, TripEntity::class], version = 2, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun placeDao(): PlaceDao
    abstract fun tripDao(): TripDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val VALID_SCENIC_DRAWABLES: Set<Int>
            get() = setOf(
                R.drawable.img_banahills,
                R.drawable.img_danang,
                R.drawable.img_halong,
                R.drawable.img_hoian,
                R.drawable.img_mykhe,
                R.drawable.img_phuquoc,
                R.drawable.img_sontra
            )

        fun resolvePlaceImageRes(placeId: String, fallbackResId: Int = R.drawable.img_danang): Int = when (placeId) {
            "bana" -> R.drawable.img_banahills
            "mykhe" -> R.drawable.img_mykhe
            "rong" -> R.drawable.img_danang
            "sontra" -> R.drawable.img_sontra
            "linhung" -> R.drawable.img_sontra
            "hoian" -> R.drawable.img_hoian
            "buncha" -> R.drawable.img_danang
            "halong" -> R.drawable.img_halong
            "phuquoc" -> R.drawable.img_phuquoc
            "resort" -> R.drawable.img_phuquoc
            else -> if (fallbackResId in VALID_SCENIC_DRAWABLES) fallbackResId else R.drawable.img_danang
        }

        fun resolveTripCoverImageRes(trip: TripEntity): Int {
            val nameLower = trip.name.lowercase()
            return when {
                trip.id == 1 -> R.drawable.img_danang
                trip.id == 2 -> R.drawable.img_halong
                trip.id == 3 -> R.drawable.img_phuquoc
                trip.coverImageResId in VALID_SCENIC_DRAWABLES -> trip.coverImageResId
                "bà nà" in nameLower || "ba na" in nameLower -> R.drawable.img_banahills
                "hội an" in nameLower || "hoi an" in nameLower -> R.drawable.img_hoian
                "hạ long" in nameLower || "ha long" in nameLower -> R.drawable.img_halong
                "phú quốc" in nameLower || "phu quoc" in nameLower || "nha trang" in nameLower -> R.drawable.img_phuquoc
                "sơn trà" in nameLower || "son tra" in nameLower -> R.drawable.img_sontra
                "mỹ khê" in nameLower || "my khe" in nameLower -> R.drawable.img_mykhe
                else -> R.drawable.img_danang
            }
        }

        fun resolveTripMemories(trip: TripEntity): List<Int> {
            val validSet = VALID_SCENIC_DRAWABLES
            if (trip.memories.all { it in validSet }) return trip.memories
            return when (trip.id) {
                1 -> listOf(R.drawable.img_danang, R.drawable.img_mykhe, R.drawable.img_hoian)
                2 -> listOf(R.drawable.img_halong, R.drawable.img_sontra)
                3 -> listOf(R.drawable.img_phuquoc, R.drawable.img_mykhe)
                else -> trip.memories.map { if (it in validSet) it else resolveTripCoverImageRes(trip) }
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "mytrip_database"
                )
                    .fallbackToDestructiveMigration(true)
                    .addCallback(AppDatabaseCallback(context.applicationContext))
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private class AppDatabaseCallback(
            private val appContext: Context
        ) : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    val database = getDatabase(appContext)
                    seedDatabase(database)
                }
            }
        }

        suspend fun seedDatabase(database: AppDatabase) {
            val placeDao = database.placeDao()
            val tripDao = database.tripDao()
            if (placeDao.countPlaces() == 0) {
                placeDao.insertAll(seedPlaces())
            }
            if (tripDao.countTrips() == 0) {
                tripDao.insertAllTrips(seedTrips())
            }
        }

        fun seedPlaces(): List<PlaceEntity> = listOf(
            PlaceEntity(
                id = "bana",
                name = "Bà Nà Hills",
                city = "Đà Nẵng",
                category = "Thăm quan",
                imageResId = R.drawable.img_banahills,
                rating = 4.8,
                xRatio = 0.18f,
                yRatio = 0.20f,
                description = "Cầu Vàng nổi tiếng giữa rừng núi, khí hậu mát mẻ quanh năm.",
                isFavorite = true
            ),
            PlaceEntity(
                id = "mykhe",
                name = "Biển Mỹ Khê",
                city = "Đà Nẵng",
                category = "Biển",
                imageResId = R.drawable.img_mykhe,
                rating = 4.9,
                xRatio = 0.52f,
                yRatio = 0.40f,
                description = "Bãi biển cát trắng dài, nước trong, hợp tắm biển và ngắm bình minh.",
                isFavorite = true
            ),
            PlaceEntity(
                id = "rong",
                name = "Cầu Rồng",
                city = "Đà Nẵng",
                category = "Thăm quan",
                imageResId = R.drawable.img_danang,
                rating = 4.7,
                xRatio = 0.40f,
                yRatio = 0.46f,
                description = "Cầu phun lửa và nước vào tối cuối tuần.",
                isFavorite = false
            ),
            PlaceEntity(
                id = "sontra",
                name = "Bán đảo Sơn Trà",
                city = "Đà Nẵng",
                category = "Thăm quan",
                imageResId = R.drawable.img_sontra,
                rating = 4.8,
                xRatio = 0.70f,
                yRatio = 0.24f,
                description = "Rừng nguyên sinh, đường ven biển và vách đá nhìn ra khơi.",
                isFavorite = false
            ),
            PlaceEntity(
                id = "linhung",
                name = "Chùa Linh Ứng",
                city = "Đà Nẵng",
                category = "Thăm quan",
                imageResId = R.drawable.img_sontra,
                rating = 4.7,
                xRatio = 0.66f,
                yRatio = 0.13f,
                description = "Tượng Quan Âm cao nhất Việt Nam nhìn ra biển.",
                isFavorite = false
            ),
            PlaceEntity(
                id = "hoian",
                name = "Phố cổ Hội An",
                city = "Quảng Nam",
                category = "Thăm quan",
                imageResId = R.drawable.img_hoian,
                rating = 4.9,
                xRatio = 0.44f,
                yRatio = 0.80f,
                description = "Đèn lồng, nhà cổ và những con hẻm nhỏ bên sông Hoài.",
                isFavorite = true
            ),
            PlaceEntity(
                id = "buncha",
                name = "Bún chả cá Bà Lan",
                city = "Đà Nẵng",
                category = "Ăn uống",
                imageResId = R.drawable.img_danang,
                rating = 4.6,
                xRatio = 0.42f,
                yRatio = 0.58f,
                description = "Quán bún chả cá lâu năm, nước dùng ngọt thanh.",
                isFavorite = false
            ),
            PlaceEntity(
                id = "halong",
                name = "Vịnh Hạ Long",
                city = "Quảng Ninh",
                category = "Thăm quan",
                imageResId = R.drawable.img_halong,
                rating = 4.9,
                xRatio = 0f,
                yRatio = 0f,
                description = "Hàng nghìn đảo đá vôi giữa làn nước xanh ngọc, đi du thuyền rất đáng.",
                isFavorite = false
            ),
            PlaceEntity(
                id = "phuquoc",
                name = "Bãi Sao",
                city = "Phú Quốc",
                category = "Biển",
                imageResId = R.drawable.img_phuquoc,
                rating = 4.8,
                xRatio = 0f,
                yRatio = 0f,
                description = "Bãi cát mịn, nước trong như ngọc, hợp nghỉ dưỡng.",
                isFavorite = false
            ),
            PlaceEntity(
                id = "resort",
                name = "Resort Vịnh Xanh",
                city = "Khánh Hòa",
                category = "Lưu trú",
                imageResId = R.drawable.img_phuquoc,
                rating = 4.5,
                xRatio = 0f,
                yRatio = 0f,
                description = "Khu nghỉ dưỡng bên vịnh, có hồ bơi và bãi biển riêng.",
                isFavorite = false
            )
        )

        fun generatePackingList(kind: String): List<PackingItem> {
            val base = mutableListOf(
                PackingItem("Giấy tờ", "CCCD / hộ chiếu", false),
                PackingItem("Giấy tờ", "Vé xe / máy bay", false),
                PackingItem("Giấy tờ", "Xác nhận khách sạn", false),
                PackingItem("Đồ cá nhân", "Thuốc cá nhân", false),
                PackingItem("Đồ cá nhân", "Kem chống nắng", false),
                PackingItem("Điện tử", "Sạc dự phòng", false),
                PackingItem("Điện tử", "Cáp sạc", false)
            )
            val extra = when (kind) {
                "Biển" -> listOf(
                    PackingItem("Quần áo", "Đồ bơi", false),
                    PackingItem("Quần áo", "Áo chống nắng", false),
                    PackingItem("Quần áo", "Dép đi biển", false),
                    PackingItem("Đồ cá nhân", "Khăn tắm", false)
                )
                "Núi" -> listOf(
                    PackingItem("Quần áo", "Áo khoác", false),
                    PackingItem("Quần áo", "Giày leo núi", false),
                    PackingItem("Đồ cá nhân", "Đèn pin", false)
                )
                else -> listOf(
                    PackingItem("Quần áo", "Giày êm", false),
                    PackingItem("Quần áo", "Áo mưa gấp", false),
                    PackingItem("Đồ cá nhân", "Ví nhỏ", false)
                )
            }
            base.addAll(extra)
            return base
        }

        fun seedTrips(): List<TripEntity> {
            val pack1 = generatePackingList("Biển").mapIndexed { index, item ->
                if (index < 2) item.copy(isChecked = true) else item
            }

            val trip1 = TripEntity(
                id = 1,
                name = "Hè Đà Nẵng – Hội An",
                coverImageResId = R.drawable.img_danang,
                startDate = "2026-12-20",
                days = 3,
                budget = 3_000_000L,
                companion = "Cặp đôi",
                tripKind = "Biển",
                plan = listOf(
                    listOf("bana", "buncha"),
                    listOf("mykhe", "rong"),
                    listOf("linhung", "hoian")
                ),
                expenses = listOf(
                    Expense("Vé Bà Nà Hills", 900_000L, "Vé & tham quan"),
                    Expense("Bún chả cá", 200_000L, "Ăn uống"),
                    Expense("Đặt cọc khách sạn", 150_000L, "Lưu trú")
                ),
                packingList = pack1,
                notes = listOf(
                    TripNote("Nhớ đặt vé Bà Nà trước 1 tuần.", "2026-11-01")
                ),
                memories = listOf(
                    R.drawable.img_danang,
                    R.drawable.img_mykhe,
                    R.drawable.img_hoian
                )
            )

            val trip2 = TripEntity(
                id = 2,
                name = "Du thuyền Vịnh Hạ Long",
                coverImageResId = R.drawable.img_halong,
                startDate = "2026-11-18",
                days = 2,
                budget = 4_000_000L,
                companion = "Bạn bè",
                tripKind = "Biển",
                plan = listOf(
                    listOf("halong"),
                    listOf("halong")
                ),
                expenses = listOf(
                    Expense("Vé du thuyền", 2_400_000L, "Vé & tham quan"),
                    Expense("Hải sản", 800_000L, "Ăn uống")
                ),
                packingList = generatePackingList("Biển"),
                notes = listOf(
                    TripNote("Hoàng hôn trên vịnh đẹp nhất.", "2026-08-11")
                ),
                memories = listOf(
                    R.drawable.img_halong,
                    R.drawable.img_sontra
                )
            )

            val trip3 = TripEntity(
                id = 3,
                name = "Nghỉ dưỡng Phú Quốc",
                coverImageResId = R.drawable.img_phuquoc,
                startDate = "2026-05-01",
                days = 4,
                budget = 8_000_000L,
                companion = "Gia đình",
                tripKind = "Biển",
                plan = listOf(
                    listOf("phuquoc"),
                    listOf("phuquoc"),
                    listOf("resort"),
                    listOf("phuquoc")
                ),
                expenses = listOf(
                    Expense("Resort 3 đêm", 5_400_000L, "Lưu trú"),
                    Expense("Vé máy bay", 1_800_000L, "Di chuyển")
                ),
                packingList = generatePackingList("Biển"),
                notes = emptyList(),
                memories = listOf(
                    R.drawable.img_phuquoc,
                    R.drawable.img_mykhe
                )
            )

            return listOf(trip1, trip2, trip3)
        }
    }
}
