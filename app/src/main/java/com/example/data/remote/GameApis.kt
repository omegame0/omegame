package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

// --- Steam Storefront Public API (official, no API key required) ---
data class SteamFeaturedCategoriesDto(
    @Json(name = "specials") val specials: SteamCategoryBucketDto? = null,
    @Json(name = "top_sellers") val topSellers: SteamCategoryBucketDto? = null,
    @Json(name = "new_releases") val newReleases: SteamCategoryBucketDto? = null,
    @Json(name = "coming_soon") val comingSoon: SteamCategoryBucketDto? = null,
)

data class SteamCategoryBucketDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "name") val name: String? = null,
    @Json(name = "items") val items: List<SteamFeaturedItemDto> = emptyList(),
)

data class SteamFeaturedItemDto(
    @Json(name = "id") val id: Long = 0L,
    @Json(name = "name") val name: String = "",
    @Json(name = "discounted") val discounted: Boolean = false,
    @Json(name = "discount_percent") val discountPercent: Int = 0,
    @Json(name = "original_price") val originalPrice: Long? = null,
    @Json(name = "final_price") val finalPrice: Long? = null,
    @Json(name = "currency") val currency: String? = null,
    @Json(name = "large_capsule_image") val largeCapsuleImage: String? = null,
    @Json(name = "small_capsule_image") val smallCapsuleImage: String? = null,
    @Json(name = "header_image") val headerImage: String? = null,
)

data class SteamStoreSearchResponseDto(
    @Json(name = "total") val total: Int = 0,
    @Json(name = "items") val items: List<SteamSearchItemDto> = emptyList(),
)

data class SteamSearchItemDto(
    @Json(name = "id") val id: Long = 0L,
    @Json(name = "name") val name: String = "",
    @Json(name = "tiny_image") val tinyImage: String? = null,
    @Json(name = "metascore") val metascore: String? = null,
    @Json(name = "price") val price: SteamSearchPriceDto? = null,
)

data class SteamSearchPriceDto(
    @Json(name = "currency") val currency: String? = null,
    @Json(name = "initial") val initial: Long = 0L,
    @Json(name = "final") val final: Long = 0L,
)

interface SteamStorefrontApi {
    @GET("featuredcategories")
    suspend fun getFeaturedCategories(
        @Query("cc") countryCode: String = "us",
        @Query("l") language: String = "english",
    ): SteamFeaturedCategoriesDto

    @GET("storesearch/")
    suspend fun searchGames(
        @Query("term") term: String,
        @Query("l") language: String = "english",
        @Query("cc") countryCode: String = "US",
    ): SteamStoreSearchResponseDto

    @GET("appdetails")
    suspend fun getAppDetailsRaw(
        @Query("appids") appIds: String,
        @Query("cc") countryCode: String = "us",
        @Query("filters") filters: String = "basic,price_overview,genres,release_date,metacritic",
    ): ResponseBody
}

// --- GOG Official Public Catalog API (no API key required) ---
data class GogCatalogResponseDto(
    @Json(name = "products") val products: List<GogProductDto> = emptyList(),
)

data class GogProductDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "title") val title: String = "",
    @Json(name = "slug") val slug: String? = null,
    @Json(name = "storeLink") val storeLink: String? = null,
    @Json(name = "coverVertical") val coverVertical: String? = null,
    @Json(name = "coverHorizontal") val coverHorizontal: String? = null,
    @Json(name = "releaseDate") val releaseDate: String? = null,
    @Json(name = "reviewsRating") val reviewsRating: Int? = null,
    @Json(name = "genres") val genres: List<GogNamedItemDto> = emptyList(),
    @Json(name = "price") val price: GogPriceDto? = null,
)

data class GogNamedItemDto(
    @Json(name = "name") val name: String = "",
)

data class GogPriceDto(
    @Json(name = "baseMoney") val baseMoney: GogMoneyDto? = null,
    @Json(name = "finalMoney") val finalMoney: GogMoneyDto? = null,
    @Json(name = "discountPercentage") val discountPercentage: Int? = null,
)

data class GogMoneyDto(
    @Json(name = "amount") val amount: String? = null,
    @Json(name = "currency") val currency: String? = null,
)

interface GogCatalogApi {
    @GET("catalog")
    suspend fun getCatalog(
        @Query("limit") limit: Int = 24,
        @Query("query") query: String? = null,
        @Query("discounted") discounted: String? = null,
        @Query("price") price: String? = null,
        @Query("order") order: String? = "desc:trending",
        @Query("countryCode") countryCode: String = "US",
        @Query("currencyCode") currencyCode: String = "USD",
        @Query("locale") locale: String = "en-US",
    ): GogCatalogResponseDto
}

// --- Epic Games Store Free Promotions API (public static JSON, no API key required) ---
data class EpicFreeResponseDto(
    @Json(name = "data") val data: EpicDataDto? = null,
)

data class EpicDataDto(
    @Json(name = "Catalog") val catalog: EpicCatalogDto? = null,
)

data class EpicCatalogDto(
    @Json(name = "searchStore") val searchStore: EpicSearchStoreDto? = null,
)

data class EpicSearchStoreDto(
    @Json(name = "elements") val elements: List<EpicElementDto> = emptyList(),
)

data class EpicElementDto(
    @Json(name = "id") val id: String = "",
    @Json(name = "title") val title: String = "",
    @Json(name = "description") val description: String? = null,
    @Json(name = "productSlug") val productSlug: String? = null,
    @Json(name = "urlSlug") val urlSlug: String? = null,
    @Json(name = "keyImages") val keyImages: List<EpicKeyImageDto> = emptyList(),
    @Json(name = "price") val price: EpicPriceWrapperDto? = null,
    @Json(name = "promotions") val promotions: EpicPromotionsDto? = null,
    @Json(name = "catalogNs") val catalogNs: EpicCatalogNsDto? = null,
    @Json(name = "offerType") val offerType: String? = null,
)

data class EpicKeyImageDto(
    @Json(name = "type") val type: String = "",
    @Json(name = "url") val url: String = "",
)

data class EpicPriceWrapperDto(
    @Json(name = "totalPrice") val totalPrice: EpicTotalPriceDto? = null,
)

data class EpicTotalPriceDto(
    @Json(name = "originalPrice") val originalPrice: Long = 0L,
    @Json(name = "discountPrice") val discountPrice: Long = 0L,
    @Json(name = "fmtPrice") val fmtPrice: EpicFmtPriceDto? = null,
)

data class EpicFmtPriceDto(
    @Json(name = "originalPrice") val originalPrice: String? = null,
)

data class EpicPromotionsDto(
    @Json(name = "promotionalOffers") val promotionalOffers: List<EpicPromoGroupDto> = emptyList(),
    @Json(name = "upcomingPromotionalOffers") val upcomingPromotionalOffers: List<EpicPromoGroupDto> = emptyList(),
)

data class EpicPromoGroupDto(
    @Json(name = "promotionalOffers") val promotionalOffers: List<EpicPromoOfferDto> = emptyList(),
)

data class EpicPromoOfferDto(
    @Json(name = "startDate") val startDate: String? = null,
    @Json(name = "endDate") val endDate: String? = null,
    @Json(name = "discountSetting") val discountSetting: EpicDiscountSettingDto? = null,
)

data class EpicDiscountSettingDto(
    @Json(name = "discountType") val discountType: String? = null,
    @Json(name = "discountPercentage") val discountPercentage: Int? = null,
)

data class EpicCatalogNsDto(
    @Json(name = "mappings") val mappings: List<EpicMappingDto> = emptyList(),
)

data class EpicMappingDto(
    @Json(name = "pageSlug") val pageSlug: String? = null,
)

interface EpicGamesApi {
    @GET("freeGamesPromotions")
    suspend fun getFreePromotions(
        @Query("locale") locale: String = "en-US",
        @Query("country") country: String = "US",
        @Query("allowCountries") allowCountries: String = "US",
    ): EpicFreeResponseDto
}

object NetworkModule {
    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", "omegame/1.0 (Android; DirectStoreCatalog)")
                    .header("Accept", "application/json")
                    .build()
                chain.proceed(request)
            }
            .addInterceptor(logging)
            .build()
    }

    val httpClient: OkHttpClient
        get() = okHttpClient

    val steamStorefrontApi: SteamStorefrontApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://store.steampowered.com/api/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(SteamStorefrontApi::class.java)
    }

    val gogCatalogApi: GogCatalogApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://catalog.gog.com/v1/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GogCatalogApi::class.java)
    }

    val epicGamesApi: EpicGamesApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://store-site-backend-static.ak.epicgames.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(EpicGamesApi::class.java)
    }
}
